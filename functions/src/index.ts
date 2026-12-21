import { initializeApp } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";
import { CallableOptions, HttpsError, onCall } from "firebase-functions/v2/https";
import { defineSecret } from "firebase-functions/params";
import { logger } from "firebase-functions";

initializeApp();

const API_BIBLE_KEY = defineSecret("API_BIBLE_KEY");

const API_BIBLE_BASE_URL = "https://rest.api.bible/v1";
const NASV_BIBLE_ID = "1e917eb2e5eb39ef-01";
const FIRESTORE_DATABASE_ID = "ai-studio-android-tikbible-a885e024-5512-46f0-ba37-8eac49a63d95";
const NASV_CACHE_COLLECTION = "nasv_cache";
const UPSTREAM_TIMEOUT_MS = 12_000;
const FUNCTION_REGION = "us-central1";

const db = getFirestore(FIRESTORE_DATABASE_ID);

// Warm-instance in-memory cache so repeated hits avoid even a Firestore read.
const memoryChapterCache = new Map<string, CachedChapterDoc>();
let memoryBooksCache: unknown[] | null = null;

const MAX_UPSTREAM_PER_BOOK_CALL = 8;

const CANONICAL_CHAPTER_COUNTS: Record<string, number> = {
  GEN: 50, EXO: 40, LEV: 27, NUM: 36, DEU: 34, JOS: 24, JDG: 21, RUT: 4,
  "1SA": 31, "2SA": 24, "1KI": 22, "2KI": 25, "1CH": 29, "2CH": 36, EZR: 10, NEH: 13,
  EST: 10, JOB: 42, PSA: 150, PRO: 31, ECC: 12, SNG: 8, ISA: 66, JER: 52,
  LAM: 5, EZK: 48, DAN: 12, HOS: 14, JOL: 3, AMO: 9, OBA: 1, JON: 4,
  MIC: 7, NAM: 3, HAB: 3, ZEP: 3, HAG: 2, ZEC: 14, MAL: 4,
  MAT: 28, MRK: 16, LUK: 24, JHN: 21, ACT: 28, ROM: 16, "1CO": 16, "2CO": 13,
  GAL: 6, EPH: 6, PHP: 4, COL: 4, "1TH": 5, "2TH": 3, "1TI": 6, "2TI": 4,
  TIT: 3, PHM: 1, HEB: 13, JAS: 5, "1PE": 5, "2PE": 3, "1JN": 5, "2JN": 1,
  "3JN": 1, JUD: 1, REV: 22,
};

const CANONICAL_BOOK_CODES = new Set<string>(Object.keys(CANONICAL_CHAPTER_COUNTS));

interface CachedChapterDoc {
  bibleId: string;
  bookCode: string;
  chapter: number;
  contentType: "html" | "text";
  content: string;
  cachedAtMs: number;
}

interface UpstreamChapterResponse {
  data?: {
    content?: string;
  };
}

interface UpstreamBooksResponse {
  data?: unknown[];
}

function readValidatedApiKey(): string {
  const key = API_BIBLE_KEY.value().trim();
  const lower = key.toLowerCase();
  const invalid =
    key.length < 16 ||
    lower.startsWith("http://") ||
    lower.startsWith("https://") ||
    lower.includes("rest.api.bible") ||
    lower.includes("your_api_bible_key") ||
    lower.includes("default_value");
  if (invalid) {
    logger.error("API_BIBLE_KEY secret is missing or malformed.");
    throw new HttpsError(
      "failed-precondition",
      "NASV service is not configured on the server yet.",
    );
  }
  return key;
}

function validateBookCode(raw: unknown): string {
  if (typeof raw !== "string") {
    throw new HttpsError("invalid-argument", "bookCode must be a string.");
  }
  const normalized = raw.trim().toUpperCase();
  if (!CANONICAL_BOOK_CODES.has(normalized)) {
    throw new HttpsError("invalid-argument", "Unsupported book code.");
  }
  return normalized;
}

function validateChapter(raw: unknown): number {
  if (typeof raw !== "number" || !Number.isInteger(raw) || raw < 1 || raw > 150) {
    throw new HttpsError("invalid-argument", "chapter must be an integer between 1 and 150.");
  }
  return raw;
}

async function fetchApiBibleJson<T>(pathAndQuery: string, apiKey: string): Promise<T> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), UPSTREAM_TIMEOUT_MS);
  try {
    const response = await fetch(`${API_BIBLE_BASE_URL}${pathAndQuery}`, {
      method: "GET",
      headers: {
        Accept: "application/json",
        "api-key": apiKey,
      },
      signal: controller.signal,
    });

    if (!response.ok) {
      logger.warn("API.Bible upstream non-OK status", { status: response.status });
      switch (response.status) {
        case 401:
        case 403:
          throw new HttpsError(
            "failed-precondition",
            "Server API.Bible credentials were rejected.",
          );
        case 404:
          throw new HttpsError("not-found", "Requested NASV chapter was not found.");
        case 429:
          throw new HttpsError(
            "resource-exhausted",
            "NASV rate limit reached. Please retry shortly.",
          );
        default:
          throw new HttpsError("unavailable", "Upstream Scripture service is unavailable.");
      }
    }

    return (await response.json()) as T;
  } catch (err) {
    if (err instanceof HttpsError) {
      throw err;
    }
    if (err instanceof Error && err.name === "AbortError") {
      throw new HttpsError("deadline-exceeded", "Scripture request timed out.");
    }
    logger.error("API.Bible upstream request failed", {
      errorName: err instanceof Error ? err.name : "Unknown",
    });
    throw new HttpsError("unavailable", "Could not reach upstream Scripture service.");
  } finally {
    clearTimeout(timer);
  }
}

const CALLABLE_OPTIONS: CallableOptions = {
  region: FUNCTION_REGION,
  enforceAppCheck: true,
  secrets: [API_BIBLE_KEY],
  maxInstances: 5,
  timeoutSeconds: 20,
};

/**
 * Returns the canonical book list for Amharic NASV (1e917eb2e5eb39ef-01).
 * Cached in memory and server-only Firestore so API.Bible is called at most once globally.
 */
export const getNasvBooks = onCall(CALLABLE_OPTIONS, async () => {
  if (memoryBooksCache && memoryBooksCache.length > 0) {
    return { bibleId: NASV_BIBLE_ID, data: memoryBooksCache, cacheHit: true };
  }

  const docRef = db.collection(NASV_CACHE_COLLECTION).doc(`${NASV_BIBLE_ID}_books`);
  try {
    const snap = await docRef.get();
    if (snap.exists) {
      const cached = snap.data()?.data;
      if (Array.isArray(cached) && cached.length > 0) {
        memoryBooksCache = cached;
        return { bibleId: NASV_BIBLE_ID, data: cached, cacheHit: true };
      }
    }
  } catch (err) {
    logger.warn("Firestore books cache read skipped", {
      errorName: err instanceof Error ? err.name : "Unknown",
    });
  }

  const apiKey = readValidatedApiKey();
  const payload = await fetchApiBibleJson<UpstreamBooksResponse>(
    `/bibles/${encodeURIComponent(NASV_BIBLE_ID)}/books?include-chapters=true`,
    apiKey,
  );
  const books = Array.isArray(payload.data) ? payload.data : [];

  if (books.length > 0) {
    memoryBooksCache = books;
    await docRef.set({
      bibleId: NASV_BIBLE_ID,
      data: books,
      cachedAtMs: Date.now(),
    }).catch((err) => {
      logger.warn("Firestore books cache write failed", {
        errorName: err instanceof Error ? err.name : "Unknown",
      });
    });
  }

  return { bibleId: NASV_BIBLE_ID, data: books, cacheHit: false };
});

const BOOK_CALLABLE_OPTIONS: CallableOptions = {
  region: FUNCTION_REGION,
  enforceAppCheck: true,
  secrets: [API_BIBLE_KEY],
  maxInstances: 5,
  timeoutSeconds: 60,
};

function parseCachedChapterDoc(
  doc: Partial<CachedChapterDoc> | undefined,
  bookCode: string,
  chapter: number,
): CachedChapterDoc | null {
  if (typeof doc?.content !== "string" || doc.content.trim().length === 0) {
    return null;
  }
  return {
    bibleId: NASV_BIBLE_ID,
    bookCode,
    chapter,
    contentType: doc.contentType === "text" ? "text" : "html",
    content: doc.content,
    cachedAtMs: typeof doc.cachedAtMs === "number" ? doc.cachedAtMs : Date.now(),
  };
}

async function fetchAndCacheChapter(
  bookCode: string,
  chapter: number,
  apiKey: string,
): Promise<CachedChapterDoc> {
  const cacheKey = `${NASV_BIBLE_ID}_${bookCode}_${chapter}`;
  const docRef = db.collection(NASV_CACHE_COLLECTION).doc(cacheKey);
  const chapterId = encodeURIComponent(`${bookCode}.${chapter}`);
  const bibleIdEncoded = encodeURIComponent(NASV_BIBLE_ID);

  let contentType: "html" | "text" = "html";
  let content = "";

  const htmlPayload = await fetchApiBibleJson<UpstreamChapterResponse>(
    `/bibles/${bibleIdEncoded}/chapters/${chapterId}` +
      "?content-type=html&include-notes=false&include-titles=true&include-chapter-numbers=false&include-verse-numbers=true",
    apiKey,
  );
  const htmlContent = typeof htmlPayload.data?.content === "string" ? htmlPayload.data.content : "";
  if (htmlContent.trim().length > 0) {
    contentType = "html";
    content = htmlContent;
  } else {
    const textPayload = await fetchApiBibleJson<UpstreamChapterResponse>(
      `/bibles/${bibleIdEncoded}/chapters/${chapterId}` +
        "?content-type=text&include-notes=false&include-titles=false&include-chapter-numbers=false&include-verse-numbers=true",
      apiKey,
    );
    contentType = "text";
    content = typeof textPayload.data?.content === "string" ? textPayload.data.content : "";
  }

  const entry: CachedChapterDoc = {
    bibleId: NASV_BIBLE_ID,
    bookCode,
    chapter,
    contentType,
    content,
    cachedAtMs: Date.now(),
  };

  if (content.trim().length > 0) {
    memoryChapterCache.set(cacheKey, entry);
    await docRef.set(entry).catch((err) => {
      logger.warn("Firestore chapter cache write failed", {
        errorName: err instanceof Error ? err.name : "Unknown",
      });
    });
  }

  return entry;
}

function validateRequestedChapters(rawChapters: unknown, bookCode: string): number[] {
  const maxChapter = CANONICAL_CHAPTER_COUNTS[bookCode] ?? 150;
  if (Array.isArray(rawChapters) && rawChapters.length > 0) {
    const unique = new Set<number>();
    for (const item of rawChapters) {
      if (typeof item === "number" && Number.isInteger(item) && item >= 1 && item <= maxChapter) {
        unique.add(item);
      }
    }
    if (unique.size === 0) {
      throw new HttpsError("invalid-argument", "No valid chapter numbers provided.");
    }
    return Array.from(unique).sort((a, b) => a - b);
  }
  return Array.from({ length: maxChapter }, (_, idx) => idx + 1);
}

/**
 * Returns HTML (or plain-text fallback) content for a single chapter of Amharic NASV (1e917eb2e5eb39ef-01).
 * Checks warm-instance memory -> server-only Firestore cache -> API.Bible (fetch once, cache forever).
 */
export const getNasvChapter = onCall(CALLABLE_OPTIONS, async (request) => {
  const data = (request.data ?? {}) as Record<string, unknown>;
  const bookCode = validateBookCode(data.bookCode);
  const chapter = validateChapter(data.chapter);
  const cacheKey = `${NASV_BIBLE_ID}_${bookCode}_${chapter}`;

  const memHit = memoryChapterCache.get(cacheKey);
  if (memHit && memHit.content.trim().length > 0) {
    return {
      bibleId: NASV_BIBLE_ID,
      bookCode,
      chapter,
      contentType: memHit.contentType,
      content: memHit.content,
      cacheHit: true,
    };
  }

  const docRef = db.collection(NASV_CACHE_COLLECTION).doc(cacheKey);
  try {
    const snap = await docRef.get();
    if (snap.exists) {
      const entry = parseCachedChapterDoc(
        snap.data() as Partial<CachedChapterDoc> | undefined,
        bookCode,
        chapter,
      );
      if (entry) {
        memoryChapterCache.set(cacheKey, entry);
        return {
          bibleId: NASV_BIBLE_ID,
          bookCode,
          chapter,
          contentType: entry.contentType,
          content: entry.content,
          cacheHit: true,
        };
      }
    }
  } catch (err) {
    logger.warn("Firestore chapter cache read skipped", {
      errorName: err instanceof Error ? err.name : "Unknown",
    });
  }

  const apiKey = readValidatedApiKey();
  const entry = await fetchAndCacheChapter(bookCode, chapter, apiKey);

  return {
    bibleId: NASV_BIBLE_ID,
    bookCode,
    chapter,
    contentType: entry.contentType,
    content: entry.content,
    cacheHit: false,
  };
});

/**
 * Batch-fetches a book's chapters for offline device download.
 * Uses memory + Firestore getAll() on the shared nasv_cache collection so warmed caches
 * serve entire books in 1 call with 0 API.Bible requests. On cold cache, fetches up to
 * MAX_UPSTREAM_PER_BOOK_CALL chapters per call and returns missingChapters to resume cleanly.
 */
export const getNasvBook = onCall(BOOK_CALLABLE_OPTIONS, async (request) => {
  const data = (request.data ?? {}) as Record<string, unknown>;
  const bookCode = validateBookCode(data.bookCode);
  const requestedChapters = validateRequestedChapters(data.chapters, bookCode);

  const results: Array<{
    chapter: number;
    contentType: "html" | "text";
    content: string;
    cacheHit: boolean;
  }> = [];
  const needFirestore: number[] = [];
  let cacheHits = 0;

  for (const ch of requestedChapters) {
    const cacheKey = `${NASV_BIBLE_ID}_${bookCode}_${ch}`;
    const memHit = memoryChapterCache.get(cacheKey);
    if (memHit && memHit.content.trim().length > 0) {
      results.push({
        chapter: ch,
        contentType: memHit.contentType,
        content: memHit.content,
        cacheHit: true,
      });
      cacheHits++;
    } else {
      needFirestore.push(ch);
    }
  }

  const missing: number[] = [];
  if (needFirestore.length > 0) {
    const foundSet = new Set<number>();
    const chunkSize = 100;
    for (let i = 0; i < needFirestore.length; i += chunkSize) {
      const slice = needFirestore.slice(i, i + chunkSize);
      const refs = slice.map((ch) =>
        db.collection(NASV_CACHE_COLLECTION).doc(`${NASV_BIBLE_ID}_${bookCode}_${ch}`),
      );
      try {
        const snaps = await db.getAll(...refs);
        snaps.forEach((snap, idx) => {
          const ch = slice[idx];
          if (!snap.exists) return;
          const entry = parseCachedChapterDoc(
            snap.data() as Partial<CachedChapterDoc> | undefined,
            bookCode,
            ch,
          );
          if (entry) {
            memoryChapterCache.set(`${NASV_BIBLE_ID}_${bookCode}_${ch}`, entry);
            results.push({
              chapter: ch,
              contentType: entry.contentType,
              content: entry.content,
              cacheHit: true,
            });
            cacheHits++;
            foundSet.add(ch);
          }
        });
      } catch (err) {
        logger.warn("Firestore batch cache read skipped", {
          bookCode,
          errorName: err instanceof Error ? err.name : "Unknown",
        });
      }
    }
    for (const ch of needFirestore) {
      if (!foundSet.has(ch)) {
        missing.push(ch);
      }
    }
  }

  let upstreamFetches = 0;
  let rateLimited = false;
  const remainingMissing: number[] = [];

  if (missing.length > 0) {
    const toFetchNow = missing.slice(0, MAX_UPSTREAM_PER_BOOK_CALL);
    const deferred = missing.slice(MAX_UPSTREAM_PER_BOOK_CALL);

    let apiKey: string | null = null;
    if (toFetchNow.length > 0) {
      try {
        apiKey = readValidatedApiKey();
      } catch (err) {
        if (results.length > 0) {
          logger.warn("API key unavailable while serving partial cached book", { bookCode });
          return {
            bibleId: NASV_BIBLE_ID,
            bookCode,
            chapters: results.sort((a, b) => a.chapter - b.chapter),
            missingChapters: missing,
            cacheHits,
            upstreamFetches: 0,
            rateLimited: false,
          };
        }
        throw err;
      }
    }

    for (let idx = 0; idx < toFetchNow.length; idx++) {
      const ch = toFetchNow[idx];
      try {
        const entry = await fetchAndCacheChapter(bookCode, ch, apiKey!);
        upstreamFetches++;
        if (entry.content.trim().length > 0) {
          results.push({
            chapter: ch,
            contentType: entry.contentType,
            content: entry.content,
            cacheHit: false,
          });
        }
      } catch (err) {
        if (err instanceof HttpsError) {
          if (err.code === "resource-exhausted") {
            rateLimited = true;
            remainingMissing.push(...toFetchNow.slice(idx));
            break;
          }
          if (err.code === "not-found") {
            logger.warn("NASV chapter not found upstream", { bookCode, chapter: ch });
            continue;
          }
          if (results.length === 0) {
            throw err;
          }
          logger.warn("Stopping book batch early after upstream error", {
            bookCode,
            chapter: ch,
            code: err.code,
          });
          remainingMissing.push(...toFetchNow.slice(idx));
          break;
        }
        if (results.length === 0) {
          throw err;
        }
        remainingMissing.push(...toFetchNow.slice(idx));
        break;
      }
    }
    remainingMissing.push(...deferred);
  }

  return {
    bibleId: NASV_BIBLE_ID,
    bookCode,
    chapters: results.sort((a, b) => a.chapter - b.chapter),
    missingChapters: remainingMissing.sort((a, b) => a - b),
    cacheHits,
    upstreamFetches,
    rateLimited,
  };
});
