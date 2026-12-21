import { CallableOptions, HttpsError, onCall } from "firebase-functions/v2/https";
import { defineSecret } from "firebase-functions/params";
import { logger } from "firebase-functions";

const API_BIBLE_KEY = defineSecret("API_BIBLE_KEY");

const API_BIBLE_BASE_URL = "https://rest.api.bible/v1";
const NASV_BIBLE_ID = "a81b73293d3080c9-01";
const UPSTREAM_TIMEOUT_MS = 12_000;
const FUNCTION_REGION = "us-central1";

const CANONICAL_BOOK_CODES = new Set<string>([
  "GEN", "EXO", "LEV", "NUM", "DEU", "JOS", "JDG", "RUT",
  "1SA", "2SA", "1KI", "2KI", "1CH", "2CH", "EZR", "NEH",
  "EST", "JOB", "PSA", "PRO", "ECC", "SNG", "ISA", "JER",
  "LAM", "EZK", "DAN", "HOS", "JOL", "AMO", "OBA", "JON",
  "MIC", "NAM", "HAB", "ZEP", "HAG", "ZEC", "MAL",
  "MAT", "MRK", "LUK", "JHN", "ACT", "ROM", "1CO", "2CO",
  "GAL", "EPH", "PHP", "COL", "1TH", "2TH", "1TI", "2TI",
  "TIT", "PHM", "HEB", "JAS", "1PE", "2PE", "1JN", "2JN",
  "3JN", "JUD", "REV",
]);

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

interface UpstreamChapterResponse {
  data?: {
    content?: string;
  };
}

interface UpstreamBooksResponse {
  data?: unknown[];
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
 * Returns the canonical book list for the pinned Amharic NASV edition (a81b73293d3080c9-01).
 * Protected by Firebase App Check; requires no user sign-in.
 */
export const getNasvBooks = onCall(CALLABLE_OPTIONS, async () => {
  const apiKey = readValidatedApiKey();
  const payload = await fetchApiBibleJson<UpstreamBooksResponse>(
    `/bibles/${encodeURIComponent(NASV_BIBLE_ID)}/books?include-chapters=true`,
    apiKey,
  );
  return {
    bibleId: NASV_BIBLE_ID,
    data: Array.isArray(payload.data) ? payload.data : [],
  };
});

/**
 * Returns HTML (or plain-text fallback) content for a single canonical chapter of NASV.
 * Strictly validates bookCode and chapter, hardcodes the Bible ID, and enforces App Check.
 */
export const getNasvChapter = onCall(CALLABLE_OPTIONS, async (request) => {
  const data = (request.data ?? {}) as Record<string, unknown>;
  const bookCode = validateBookCode(data.bookCode);
  const chapter = validateChapter(data.chapter);
  const apiKey = readValidatedApiKey();

  const chapterId = encodeURIComponent(`${bookCode}.${chapter}`);
  const bibleIdEncoded = encodeURIComponent(NASV_BIBLE_ID);

  const htmlPayload = await fetchApiBibleJson<UpstreamChapterResponse>(
    `/bibles/${bibleIdEncoded}/chapters/${chapterId}` +
      "?content-type=html&include-notes=false&include-titles=true&include-chapter-numbers=false&include-verse-numbers=true",
    apiKey,
  );
  const htmlContent = typeof htmlPayload.data?.content === "string" ? htmlPayload.data.content : "";
  if (htmlContent.trim().length > 0) {
    return {
      bibleId: NASV_BIBLE_ID,
      bookCode,
      chapter,
      contentType: "html",
      content: htmlContent,
    };
  }

  const textPayload = await fetchApiBibleJson<UpstreamChapterResponse>(
    `/bibles/${bibleIdEncoded}/chapters/${chapterId}` +
      "?content-type=text&include-notes=false&include-titles=false&include-chapter-numbers=false&include-verse-numbers=true",
    apiKey,
  );
  const textContent = typeof textPayload.data?.content === "string" ? textPayload.data.content : "";
  return {
    bibleId: NASV_BIBLE_ID,
    bookCode,
    chapter,
    contentType: "text",
    content: textContent,
  };
});
