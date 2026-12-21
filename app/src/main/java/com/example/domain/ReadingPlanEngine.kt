package com.example.domain

import com.example.data.bible.BibleBook
import com.example.data.bible.ChapterRef
import kotlin.math.ceil

enum class ReadingPlanGroup(val titleEn: String, val titleAm: String) {
    OVERVIEW("Complete Bibles & Testaments", "ሙሉ መጽሐፍ ቅዱስና ኪዳናት"),
    CATEGORY("Book Categories", "የመጻሕፍት ምድቦች"),
    CUSTOM("Custom Selection", "ብጁ ምርጫ");

    fun localizedTitle(uiLang: String): String = if (uiLang == "am") titleAm else titleEn
}

enum class ReadingPlanType(
    val id: String,
    val titleEn: String,
    val titleAm: String,
    val descriptionEn: String,
    val descriptionAm: String,
    val group: ReadingPlanGroup,
) {
    WHOLE_BIBLE(
        id = "whole_bible",
        titleEn = "Whole Bible",
        titleAm = "ሙሉ መጽሐፍ ቅዱስ",
        descriptionEn = "Genesis through Revelation — 66 books, 1,189 chapters.",
        descriptionAm = "ከዘፍጥረት እስከ ራእይ — 66 መጻሕፍት፣ 1,189 ምዕራፎች።",
        group = ReadingPlanGroup.OVERVIEW,
    ),
    OLD_TESTAMENT(
        id = "old_testament",
        titleEn = "Old Testament",
        titleAm = "ብሉይ ኪዳን",
        descriptionEn = "Genesis through Malachi — 39 books, 929 chapters.",
        descriptionAm = "ከዘፍጥረት እስከ ሚልክያስ — 39 መጻሕፍት፣ 929 ምዕራፎች።",
        group = ReadingPlanGroup.OVERVIEW,
    ),
    NEW_TESTAMENT(
        id = "new_testament",
        titleEn = "New Testament",
        titleAm = "ሐዲስ ኪዳን",
        descriptionEn = "Matthew through Revelation — 27 books, 260 chapters.",
        descriptionAm = "ከማቴዎስ እስከ ራእይ — 27 መጻሕፍት፣ 260 ምዕራፎች።",
        group = ReadingPlanGroup.OVERVIEW,
    ),
    GOSPELS(
        id = "gospels",
        titleEn = "Four Gospels",
        titleAm = "አራቱ ወንጌላት",
        descriptionEn = "Matthew, Mark, Luke & John — 4 books, 89 chapters.",
        descriptionAm = "ማቴዎስ፣ ማርቆስ፣ ሉቃስና ዮሐንስ — 4 መጻሕፍት፣ 89 ምዕራፎች።",
        group = ReadingPlanGroup.CATEGORY,
    ),
    PAUL_LETTERS(
        id = "paul_letters",
        titleEn = "Paul's Letters",
        titleAm = "የጳውሎስ መልእክቶች",
        descriptionEn = "Romans through Philemon — 13 books, 87 chapters.",
        descriptionAm = "ከሮሜ እስከ ፊልሞና — 13 መጻሕፍት፣ 87 ምዕራፎች።",
        group = ReadingPlanGroup.CATEGORY,
    ),
    GENERAL_LETTERS(
        id = "general_letters",
        titleEn = "General Letters",
        titleAm = "አጠቃላይ መልእክቶች",
        descriptionEn = "Hebrews through Jude — 8 books, 34 chapters.",
        descriptionAm = "ከዕብራውያን እስከ ይሁዳ — 8 መጻሕፍት፣ 34 ምዕራፎች።",
        group = ReadingPlanGroup.CATEGORY,
    ),
    LAW_TORAH(
        id = "law_torah",
        titleEn = "Law (Pentateuch)",
        titleAm = "ኦሪት (ሕግ)",
        descriptionEn = "Genesis through Deuteronomy — 5 books, 187 chapters.",
        descriptionAm = "ከዘፍጥረት እስከ ዘዳግም — 5 መጻሕፍት፣ 187 ምዕራፎች።",
        group = ReadingPlanGroup.CATEGORY,
    ),
    HISTORY(
        id = "history",
        titleEn = "Historical Books",
        titleAm = "የታሪክ መጻሕፍት",
        descriptionEn = "Joshua through Esther — 12 books, 249 chapters.",
        descriptionAm = "ከኢያሱ እስከ አስቴር — 12 መጻሕፍት፣ 249 ምዕራፎች።",
        group = ReadingPlanGroup.CATEGORY,
    ),
    PSALMS_PROVERBS(
        id = "psalms_proverbs",
        titleEn = "Psalms & Proverbs",
        titleAm = "መዝሙረ ዳዊትና ምሳሌ",
        descriptionEn = "Daily worship and wisdom — 2 books, 181 chapters.",
        descriptionAm = "ዕለታዊ ምስጋናና ጥበብ — 2 መጻሕፍት፣ 181 ምዕራፎች።",
        group = ReadingPlanGroup.CATEGORY,
    ),
    WISDOM_POETRY(
        id = "wisdom_poetry",
        titleEn = "Wisdom & Poetry",
        titleAm = "የጥበብና የቅኔ መጻሕፍት",
        descriptionEn = "Job through Song of Solomon — 5 books, 243 chapters.",
        descriptionAm = "ከኢዮብ እስከ መኃልየ መኃልይ — 5 መጻሕፍት፣ 243 ምዕራፎች።",
        group = ReadingPlanGroup.CATEGORY,
    ),
    PROPHETS(
        id = "prophets",
        titleEn = "Prophets",
        titleAm = "የነቢያት መጻሕፍት",
        descriptionEn = "Isaiah through Malachi — 17 books, 250 chapters.",
        descriptionAm = "ከኢሳይያስ እስከ ሚልክያስ — 17 መጻሕፍት፣ 250 ምዕራፎች።",
        group = ReadingPlanGroup.CATEGORY,
    ),
    BY_BOOK(
        id = "by_book",
        titleEn = "By Book",
        titleAm = "በአንድ መጽሐፍ",
        descriptionEn = "Focus on one specific book from chapter 1 to the end.",
        descriptionAm = "አንድ መጽሐፍ መርጠው ከመጀመሪያው እስከ መጨረሻ ያንብቡ።",
        group = ReadingPlanGroup.CUSTOM,
    ),
    CUSTOM_BOOKS(
        id = "custom_books",
        titleEn = "Custom Books",
        titleAm = "ብጁ የመጻሕፍት ምርጫ",
        descriptionEn = "Mix and match any books you want from all 66 books.",
        descriptionAm = "ከ66ቱ መጻሕፍት የሚፈልጉትን ሁሉ በመምረጥ የራስዎን ዕቅድ ይፍጠሩ።",
        group = ReadingPlanGroup.CUSTOM,
    );

    fun localizedTitle(uiLang: String): String = if (uiLang == "am") titleAm else titleEn
    fun localizedDesc(uiLang: String): String = if (uiLang == "am") descriptionAm else descriptionEn

    companion object {
        fun fromId(id: String): ReadingPlanType =
            entries.firstOrNull { it.id == id } ?: NEW_TESTAMENT
    }
}

object CanonicalBibleCatalog {
    val books: List<BibleBook> = listOf(
        BibleBook(1, "GEN", "OT", "Genesis", "ኦሪት ዘፍጥረት", 50),
        BibleBook(2, "EXO", "OT", "Exodus", "ኦሪት ዘጸአት", 40),
        BibleBook(3, "LEV", "OT", "Leviticus", "ኦሪት ዘሌዋውያን", 27),
        BibleBook(4, "NUM", "OT", "Numbers", "ኦሪት ዘኍልቍ", 36),
        BibleBook(5, "DEU", "OT", "Deuteronomy", "ኦሪት ዘዳግም", 34),
        BibleBook(6, "JOS", "OT", "Joshua", "መጽሐፈ ኢያሱ", 24),
        BibleBook(7, "JDG", "OT", "Judges", "መጽሐፈ መሳፍንት", 21),
        BibleBook(8, "RUT", "OT", "Ruth", "መጽሐፈ ሩት", 4),
        BibleBook(9, "1SA", "OT", "1 Samuel", "መጽሐፈ ሳሙኤል ቀዳማዊ", 31),
        BibleBook(10, "2SA", "OT", "2 Samuel", "መጽሐፈ ሳሙኤል ካልዕ", 24),
        BibleBook(11, "1KI", "OT", "1 Kings", "መጽሐፈ ነገሥት ቀዳማዊ", 22),
        BibleBook(12, "2KI", "OT", "2 Kings", "መጽሐፈ ነገሥት ካልዕ", 25),
        BibleBook(13, "1CH", "OT", "1 Chronicles", "መጽሐፈ ዜና መዋዕል ቀዳማዊ", 29),
        BibleBook(14, "2CH", "OT", "2 Chronicles", "መጽሐፈ ዜና መዋዕል ካልዕ", 36),
        BibleBook(15, "EZR", "OT", "Ezra", "መጽሐፈ ዕዝራ", 10),
        BibleBook(16, "NEH", "OT", "Nehemiah", "መጽሐፈ ነህምያ", 13),
        BibleBook(17, "EST", "OT", "Esther", "መጽሐፈ አስቴር", 10),
        BibleBook(18, "JOB", "OT", "Job", "መጽሐፈ ኢዮብ", 42),
        BibleBook(19, "PSA", "OT", "Psalms", "መዝሙረ ዳዊት", 150),
        BibleBook(20, "PRO", "OT", "Proverbs", "መጽሐፈ ምሳሌ", 31),
        BibleBook(21, "ECC", "OT", "Ecclesiastes", "መጽሐፈ መክብብ", 12),
        BibleBook(22, "SNG", "OT", "Song of Solomon", "መኃልየ መኃልይ ዘሰሎሞን", 8),
        BibleBook(23, "ISA", "OT", "Isaiah", "ትንቢተ ኢሳይያስ", 66),
        BibleBook(24, "JER", "OT", "Jeremiah", "ትንቢተ ኤርምያስ", 52),
        BibleBook(25, "LAM", "OT", "Lamentations", "ሰቆቃወ ኤርምያስ", 5),
        BibleBook(26, "EZK", "OT", "Ezekiel", "ትንቢተ ሕዝቅኤል", 48),
        BibleBook(27, "DAN", "OT", "Daniel", "ትንቢተ ዳንኤል", 12),
        BibleBook(28, "HOS", "OT", "Hosea", "ትንቢተ ሆሴዕ", 14),
        BibleBook(29, "JOL", "OT", "Joel", "ትንቢተ ኢዮኤል", 3),
        BibleBook(30, "AMO", "OT", "Amos", "ትንቢተ አሞጽ", 9),
        BibleBook(31, "OBA", "OT", "Obadiah", "ትንቢተ አብድዩ", 1),
        BibleBook(32, "JON", "OT", "Jonah", "ትንቢተ ዮናስ", 4),
        BibleBook(33, "MIC", "OT", "Micah", "ትንቢተ ሚክያስ", 7),
        BibleBook(34, "NAM", "OT", "Nahum", "ትንቢተ ናሆም", 3),
        BibleBook(35, "HAB", "OT", "Habakkuk", "ትንቢተ ዕንባቆም", 3),
        BibleBook(36, "ZEP", "OT", "Zephaniah", "ትንቢተ ሶፎንያስ", 3),
        BibleBook(37, "HAG", "OT", "Haggai", "ትንቢተ ሐጌ", 2),
        BibleBook(38, "ZEC", "OT", "Zechariah", "ትንቢተ ዘካርያስ", 14),
        BibleBook(39, "MAL", "OT", "Malachi", "ትንቢተ ሚልክያስ", 4),
        BibleBook(40, "MAT", "NT", "Matthew", "የማቴዎስ ወንጌል", 28),
        BibleBook(41, "MRK", "NT", "Mark", "የማርቆስ ወንጌል", 16),
        BibleBook(42, "LUK", "NT", "Luke", "የሉቃስ ወንጌል", 24),
        BibleBook(43, "JHN", "NT", "John", "የዮሐንስ ወንጌል", 21),
        BibleBook(44, "ACT", "NT", "Acts", "የሐዋርያት ሥራ", 28),
        BibleBook(45, "ROM", "NT", "Romans", "ወደ ሮሜ ሰዎች", 16),
        BibleBook(46, "1CO", "NT", "1 Corinthians", "1ኛ ወደ ቆሮንቶስ ሰዎች", 16),
        BibleBook(47, "2CO", "NT", "2 Corinthians", "2ኛ ወደ ቆሮንቶስ ሰዎች", 13),
        BibleBook(48, "GAL", "NT", "Galatians", "ወደ ገላትያ ሰዎች", 6),
        BibleBook(49, "EPH", "NT", "Ephesians", "ወደ ኤፌሶን ሰዎች", 6),
        BibleBook(50, "PHP", "NT", "Philippians", "ወደ ፊልጵስዩስ ሰዎች", 4),
        BibleBook(51, "COL", "NT", "Colossians", "ወደ ቆላስይስ ሰዎች", 4),
        BibleBook(52, "1TH", "NT", "1 Thessalonians", "1ኛ ወደ ተሰሎንቄ ሰዎች", 5),
        BibleBook(53, "2TH", "NT", "2 Thessalonians", "2ኛ ወደ ተሰሎንቄ ሰዎች", 3),
        BibleBook(54, "1TI", "NT", "1 Timothy", "1ኛ ወደ ጢሞቴዎስ", 6),
        BibleBook(55, "2TI", "NT", "2 Timothy", "2ኛ ወደ ጢሞቴዎስ", 4),
        BibleBook(56, "TIT", "NT", "Titus", "ወደ ቲቶ", 3),
        BibleBook(57, "PHM", "NT", "Philemon", "ወደ ፊልሞና", 1),
        BibleBook(58, "HEB", "NT", "Hebrews", "ወደ ዕብራውያን", 13),
        BibleBook(59, "JAS", "NT", "James", "የያዕቆብ መልእክት", 5),
        BibleBook(60, "1PE", "NT", "1 Peter", "1ኛ የጴጥሮስ መልእክት", 5),
        BibleBook(61, "2PE", "NT", "2 Peter", "2ኛ የጴጥሮስ መልእክት", 3),
        BibleBook(62, "1JN", "NT", "1 John", "1ኛ የዮሐንስ መልእክት", 5),
        BibleBook(63, "2JN", "NT", "2 John", "2ኛ የዮሐንስ መልእክት", 1),
        BibleBook(64, "3JN", "NT", "3 John", "3ኛ የዮሐንስ መልእክት", 1),
        BibleBook(65, "JUD", "NT", "Jude", "የይሁዳ መልእክት", 1),
        BibleBook(66, "REV", "NT", "Revelation", "የዮሐንስ ራእይ", 22),
    )

    val byCode: Map<String, BibleBook> = books.associateBy { it.usfmCode }

    fun localizedBookName(bookCode: String, uiLang: String): String =
        byCode[bookCode]?.localizedName(uiLang) ?: bookCode

    fun adjacentChapter(
        bookCode: String,
        chapter: Int,
        delta: Int,
        availableBooks: List<BibleBook> = books,
    ): ChapterRef? {
        if (delta == 0) return ChapterRef(bookCode, chapter)
        val catalog = if (availableBooks.any { it.usfmCode == bookCode }) availableBooks else books
        val idx = catalog.indexOfFirst { it.usfmCode == bookCode }
        if (idx < 0) return null
        val currentBook = catalog[idx]
        return if (delta > 0) {
            when {
                chapter < currentBook.chapterCount -> ChapterRef(bookCode, chapter + 1)
                idx + 1 < catalog.size -> ChapterRef(catalog[idx + 1].usfmCode, 1)
                else -> null
            }
        } else {
            when {
                chapter > 1 -> ChapterRef(bookCode, chapter - 1)
                idx - 1 >= 0 -> {
                    val prevBook = catalog[idx - 1]
                    ChapterRef(prevBook.usfmCode, prevBook.chapterCount)
                }
                else -> null
            }
        }
    }
}

object ReadingPlanEngine {

    const val MIN_DAILY_CHAPTERS = 1
    const val MAX_DAILY_CHAPTERS = 10

    val GOSPELS_CODES = setOf("MAT", "MRK", "LUK", "JHN")
    val PAUL_LETTERS_CODES = setOf(
        "ROM", "1CO", "2CO", "GAL", "EPH", "PHP", "COL",
        "1TH", "2TH", "1TI", "2TI", "TIT", "PHM",
    )
    val GENERAL_LETTERS_CODES = setOf("HEB", "JAS", "1PE", "2PE", "1JN", "2JN", "3JN", "JUD")
    val LAW_TORAH_CODES = setOf("GEN", "EXO", "LEV", "NUM", "DEU")
    val HISTORY_CODES = setOf("JOS", "JDG", "RUT", "1SA", "2SA", "1KI", "2KI", "1CH", "2CH", "EZR", "NEH", "EST")
    val PSALMS_PROVERBS_CODES = setOf("PSA", "PRO")
    val WISDOM_POETRY_CODES = setOf("JOB", "PSA", "PRO", "ECC", "SNG")
    val PROPHETS_CODES = setOf(
        "ISA", "JER", "LAM", "EZK", "DAN", "HOS", "JOL", "AMO",
        "OBA", "JON", "MIC", "NAM", "HAB", "ZEP", "HAG", "ZEC", "MAL",
    )

    fun booksForPlan(
        plan: ReadingPlanType,
        customBookCodes: List<String> = emptyList(),
    ): List<BibleBook> = when (plan) {
        ReadingPlanType.WHOLE_BIBLE -> CanonicalBibleCatalog.books
        ReadingPlanType.OLD_TESTAMENT -> CanonicalBibleCatalog.books.filter { it.testament == "OT" }
        ReadingPlanType.NEW_TESTAMENT -> CanonicalBibleCatalog.books.filter { it.testament == "NT" }
        ReadingPlanType.GOSPELS -> CanonicalBibleCatalog.books.filter { it.usfmCode in GOSPELS_CODES }
        ReadingPlanType.PAUL_LETTERS -> CanonicalBibleCatalog.books.filter { it.usfmCode in PAUL_LETTERS_CODES }
        ReadingPlanType.GENERAL_LETTERS -> CanonicalBibleCatalog.books.filter { it.usfmCode in GENERAL_LETTERS_CODES }
        ReadingPlanType.LAW_TORAH -> CanonicalBibleCatalog.books.filter { it.usfmCode in LAW_TORAH_CODES }
        ReadingPlanType.HISTORY -> CanonicalBibleCatalog.books.filter { it.usfmCode in HISTORY_CODES }
        ReadingPlanType.PSALMS_PROVERBS -> CanonicalBibleCatalog.books.filter { it.usfmCode in PSALMS_PROVERBS_CODES }
        ReadingPlanType.WISDOM_POETRY -> CanonicalBibleCatalog.books.filter { it.usfmCode in WISDOM_POETRY_CODES }
        ReadingPlanType.PROPHETS -> CanonicalBibleCatalog.books.filter { it.usfmCode in PROPHETS_CODES }
        ReadingPlanType.BY_BOOK -> {
            val chosen = customBookCodes.firstOrNull { it in CanonicalBibleCatalog.byCode } ?: "JHN"
            listOfNotNull(CanonicalBibleCatalog.byCode[chosen])
        }
        ReadingPlanType.CUSTOM_BOOKS -> {
            val validSet = customBookCodes.filter { it in CanonicalBibleCatalog.byCode }.toSet()
            if (validSet.isEmpty()) {
                listOfNotNull(CanonicalBibleCatalog.byCode["JHN"])
            } else {
                CanonicalBibleCatalog.books.filter { it.usfmCode in validSet }
            }
        }
    }

    fun chaptersForPlan(
        plan: ReadingPlanType,
        customBookCodes: List<String> = emptyList(),
    ): List<ChapterRef> = booksForPlan(plan, customBookCodes).flatMap { book ->
        (1..book.chapterCount).map { ch -> ChapterRef(book.usfmCode, ch) }
    }

    fun stateKey(
        plan: ReadingPlanType,
        customBookCodes: List<String> = emptyList(),
    ): String = when (plan) {
        ReadingPlanType.BY_BOOK -> {
            val book = booksForPlan(plan, customBookCodes).firstOrNull()?.usfmCode ?: "JHN"
            "by_book_$book"
        }
        ReadingPlanType.CUSTOM_BOOKS -> {
            val books = booksForPlan(plan, customBookCodes).joinToString(",") { it.usfmCode }
            "custom_${books.hashCode().toUInt().toString(16)}"
        }
        else -> plan.id
    }

    fun localizedPlanLabel(
        plan: ReadingPlanType,
        customBookCodes: List<String>,
        uiLang: String,
    ): String = when (plan) {
        ReadingPlanType.BY_BOOK -> {
            val book = booksForPlan(plan, customBookCodes).firstOrNull()
            if (book != null) book.localizedName(uiLang) else plan.localizedTitle(uiLang)
        }
        ReadingPlanType.CUSTOM_BOOKS -> {
            val books = booksForPlan(plan, customBookCodes)
            if (books.size == 1) {
                books.first().localizedName(uiLang)
            } else if (uiLang == "am") {
                "ብጁ (${books.size} መጻሕፍት)"
            } else {
                "Custom (${books.size} books)"
            }
        }
        else -> plan.localizedTitle(uiLang)
    }

    fun estimateDays(totalChapters: Int, dailyGoalChapters: Int): Int {
        if (totalChapters <= 0) return 0
        val daily = dailyGoalChapters.coerceIn(MIN_DAILY_CHAPTERS, MAX_DAILY_CHAPTERS)
        return ceil(totalChapters.toDouble() / daily.toDouble()).toInt()
    }

    fun getTodaysChapters(
        plan: ReadingPlanType,
        currentIndex: Int,
        dailyGoalChapters: Int,
        customBookCodes: List<String> = emptyList(),
    ): List<ChapterRef> {
        val all = chaptersForPlan(plan, customBookCodes)
        if (all.isEmpty()) return emptyList()
        val start = ((currentIndex % all.size) + all.size) % all.size
        val count = dailyGoalChapters.coerceIn(MIN_DAILY_CHAPTERS, MAX_DAILY_CHAPTERS)
        return (0 until count).map { offset ->
            all[(start + offset) % all.size]
        }
    }

    fun advanceIndex(
        plan: ReadingPlanType,
        currentIndex: Int,
        chaptersRead: Int,
        customBookCodes: List<String> = emptyList(),
    ): Int {
        val total = chaptersForPlan(plan, customBookCodes).size
        if (total == 0) return 0
        return (currentIndex + chaptersRead.coerceAtLeast(1)) % total
    }

    fun formatPassageSummary(chapters: List<ChapterRef>, uiLang: String): String {
        if (chapters.isEmpty()) return ""
        val first = chapters.first()
        val last = chapters.last()
        val firstBook = CanonicalBibleCatalog.localizedBookName(first.bookCode, uiLang)
        val lastBook = CanonicalBibleCatalog.localizedBookName(last.bookCode, uiLang)
        return when {
            chapters.size == 1 -> "$firstBook ${first.chapter}"
            first.bookCode == last.bookCode -> "$firstBook ${first.chapter}–${last.chapter}"
            else -> "$firstBook ${first.chapter} – $lastBook ${last.chapter}"
        }
    }
}
