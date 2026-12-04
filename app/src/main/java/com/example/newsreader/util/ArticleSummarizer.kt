package com.example.newsreader.util

fun summarizeArticle(fullText: String): String {
    if (fullText.isBlank()) return ""
    val lines = fullText.lines().map { it.trim() }.filter { it.isNotBlank() }
    if (lines.isEmpty()) return ""

    val title = if (lines.first().length < 120 && !lines.first().endsWith(".")) lines.first() else ""
    val bodyLines = if (title.isNotEmpty() && lines.size > 1) lines.drop(1) else lines

    // Tokenize sentences per paragraph to avoid merging unrelated paragraphs or headlines
    val rawSentences = mutableListOf<String>()
    for (line in bodyLines) {
        val cleanLine = line.trim()
        if (cleanLine.isBlank() || cleanLine.startsWith("Copyright", ignoreCase = true)) continue

        val lineWithPunct = if (!cleanLine.endsWith(".") && !cleanLine.endsWith("!") && !cleanLine.endsWith("?")) {
            "$cleanLine."
        } else {
            cleanLine
        }

        val protected = lineWithPunct.replace(
            Regex("(?<=\\b(Mr|Mrs|Ms|Dr|Prof|Gov|Pres|Sen|Rep|St|U\\.S|U\\.K|E\\.U|Jan|Feb|Mar|Apr|Jun|Jul|Aug|Sep|Oct|Nov|Dec|a\\.m|p\\.m|vs|No|Vol|Inc|Co|Corp|Ltd))\\."),
            "___DOT___"
        )

        val paragraphSentences = protected.split(Regex("(?<=[.!?])\\s+"))
            .map { it.replace("___DOT___", ".").trim() }
            .filter { it.length >= 25 && it.contains(" ") }

        rawSentences.addAll(paragraphSentences)
    }

    if (rawSentences.isEmpty()) return fullText
    if (rawSentences.size <= 3) {
        return buildString {
            if (title.isNotEmpty()) append("ARTICLE SUMMARY:\n$title\n\nKEY HIGHLIGHTS:\n") else append("ARTICLE SUMMARY:\n\n")
            rawSentences.forEach { s ->
                val formatted = if (!s.endsWith(".") && !s.endsWith("!") && !s.endsWith("?")) "$s." else s
                append("• ")
                append(formatted)
                append("\n\n")
            }
        }.trim()
    }

    // Comprehensive stop-words list (English + Romanian news noise)
    val stopWords = setOf(
        "the", "a", "an", "and", "or", "but", "in", "on", "at", "to", "for", "of", "with", "by", "from", "up", "about",
        "into", "over", "after", "is", "are", "was", "were", "be", "been", "being", "have", "has", "had", "do", "does",
        "did", "that", "this", "these", "those", "it", "its", "said", "says", "told", "according", "reported", "added",
        "spoke", "also", "would", "could", "should", "will", "may", "more", "their", "there", "which", "when", "where",
        "who", "what", "why", "how", "other", "than", "them", "some", "many", "such", "time", "year", "years", "one",
        "two", "first", "last", "new", "mr", "mrs", "ms", "dr",
        "si", "cu", "din", "pe", "care", "este", "sunt", "pentru", "ca", "mai", "sau", "fost", "prin", "dintre",
        "spus", "spune", "declarat", "potrivit", "conform", "adaugat", "arata", "mult", "multe", "aceasta", "acest",
        "aici", "acum", "cand", "cum", "fara", "dupa"
    )

    // Calculate keyword frequency scores
    val wordCounts = mutableMapOf<String, Int>()
    rawSentences.forEach { sentence ->
        sentence.lowercase().split(Regex("\\W+")).forEach { word ->
            if (word.length > 3 && word !in stopWords) {
                wordCounts[word] = (wordCounts[word] ?: 0) + 1
            }
        }
    }

    val maxFreq = wordCounts.values.maxOrNull()?.coerceAtLeast(1) ?: 1

    // Disambiguate dangling pronouns that break logical flow
    val danglingPronounsRegex = Regex("^(he|she|they|his|her|its|their|this|these|however|moreover|furthermore|el|ea|ei|ele|acesta|aceasta|in plus)\\b", RegexOption.IGNORE_CASE)

    // Score sentences based on position, thematic keywords, proper nouns, and context cohesion
    val scoredSentences = rawSentences.mapIndexed { index, sentence ->
        val words = sentence.lowercase().split(Regex("\\W+")).filter { it.length > 3 && it !in stopWords }

        // 1. Position Weight: Lead sentence gets maximum priority
        val positionWeight = when (index) {
            0 -> 3.5 // Essential lead proposition
            1 -> 2.2
            2 -> 1.8
            else -> 1.0
        }

        // 2. Keyword density score
        val keywordScore = if (words.isNotEmpty()) words.sumOf { wordCounts[it] ?: 0 }.toDouble() / (words.size * maxFreq) else 0.0

        // 3. Proper noun & numeric data bonus
        val properNounCount = sentence.split("\\s+".toRegex()).count { it.firstOrNull()?.isUpperCase() == true && !it.startsWith("The") }
        val numericCount = sentence.split("\\s+".toRegex()).count { it.any { char -> char.isDigit() } }
        val factBonus = (properNounCount * 0.15) + (numericCount * 0.20)

        // 4. Penalty for sentences starting with dangling pronouns without self-contained context
        val coherencePenalty = if (index > 0 && danglingPronounsRegex.containsMatchIn(sentence)) 0.6 else 1.0

        val totalScore = (positionWeight * (1.0 + keywordScore + factBonus)) * coherencePenalty
        index to totalScore
    }

    // Pick 3-5 top cohesive highlights
    val countToPick = (rawSentences.size * 0.30).toInt().coerceIn(3, 5)

    // Always include index 0 (Lead sentence) to preserve logical foundation
    val topIndices = mutableSetOf(0)

    val candidateIndices = scoredSentences
        .sortedByDescending { it.second }
        .map { it.first }

    for (idx in candidateIndices) {
        if (topIndices.size >= countToPick) break
        topIndices.add(idx)
    }

    // Restore original chronological order of selected sentences for logical narrative flow
    val orderedIndices = topIndices.sorted()

    return buildString {
        if (title.isNotEmpty()) {
            append("ARTICLE SUMMARY:\n")
            append(title)
            append("\n\nKEY HIGHLIGHTS:\n")
        } else {
            append("ARTICLE SUMMARY:\n\n")
        }
        orderedIndices.forEach { idx ->
            val sentenceText = rawSentences[idx].trim()
            val formattedSentence = if (!sentenceText.endsWith(".") && !sentenceText.endsWith("!") && !sentenceText.endsWith("?")) {
                "$sentenceText."
            } else {
                sentenceText
            }
            append("• ")
            append(formattedSentence)
            append("\n\n")
        }
    }.trim()
}
