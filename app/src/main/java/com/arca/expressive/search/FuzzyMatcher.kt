package com.arca.expressive.search

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class FuzzyMatchResult(
    val matched: Boolean,
    val score: Int
)

object FuzzyMatcher {

    private const val MAX_OSA_LEN = 64

    private class OsaScratch {
        var prevPrev = IntArray(MAX_OSA_LEN + 1)
        var prev = IntArray(MAX_OSA_LEN + 1)
        var curr = IntArray(MAX_OSA_LEN + 1)
    }

    private val scratchLocal = ThreadLocal.withInitial { OsaScratch() }

    fun scoreMatch(
        query: String,
        candidateName: String,
        candidatePath: String
    ): FuzzyMatchResult {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return FuzzyMatchResult(matched = true, score = 1)
        }

        val normalizedQuery = trimmed.replace('\\', '/')
        val qLower = normalizedQuery.lowercase()
        val nameLower = candidateName.lowercase()
        val pathLower = candidatePath.replace('\\', '/').lowercase()

        // Single-token fast path (no whitespace, no wildcard, no slash)
        if (' ' !in qLower && '\t' !in qLower && '*' !in qLower && '?' !in qLower && '/' !in qLower) {
            return scoreSinglePlainToken(
                token = qLower,
                rawName = candidateName,
                nameLower = nameLower,
                pathLower = pathLower
            )
        }

        val tokens = qLower.split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) {
            return FuzzyMatchResult(matched = true, score = 1)
        }

        // Whole-query wildcard fast check if single token
        if (tokens.size == 1) {
            val tok = tokens[0]
            return scoreSingleToken(tok, candidateName, nameLower, pathLower)
        }

        var totalScore = 0
        var minTokenScore = Int.MAX_VALUE
        var allMatchedOnName = true

        for (tok in tokens) {
            val res = scoreSingleToken(tok, candidateName, nameLower, pathLower)
            if (!res.matched) {
                return FuzzyMatchResult(matched = false, score = 0)
            }
            if (res.score < 2_500) {
                allMatchedOnName = false
            }
            totalScore += res.score
            if (res.score < minTokenScore) {
                minTokenScore = res.score
            }
        }

        val avg = totalScore / tokens.size
        val combined = if (allMatchedOnName) {
            (avg + minTokenScore) / 2 + 150
        } else {
            min(avg, 2_450)
        }
        return FuzzyMatchResult(matched = true, score = combined.coerceAtLeast(1_000))
    }

    private fun scoreSingleToken(
        token: String,
        rawName: String,
        nameLower: String,
        pathLower: String
    ): FuzzyMatchResult {
        if ('*' in token || '?' in token) {
            return scoreWildcardToken(token, nameLower, pathLower)
        }
        if ('/' in token) {
            return scoreSlashPathToken(token, rawName, nameLower, pathLower)
        }
        return scoreSinglePlainToken(token, rawName, nameLower, pathLower)
    }

    private fun scoreSinglePlainToken(
        token: String,
        rawName: String,
        nameLower: String,
        pathLower: String
    ): FuzzyMatchResult {
        val nameScore = scoreAgainstName(token, rawName, nameLower)
        if (nameScore >= 4_500) {
            return FuzzyMatchResult(matched = true, score = nameScore)
        }

        // If name already got a 2-3 edit or subsequence score, return it unless path has a stronger exact path match
        if (nameScore > 0) {
            return FuzzyMatchResult(matched = true, score = nameScore)
        }

        val pathScore = scoreAgainstPath(token, pathLower)
        return if (pathScore > 0) {
            FuzzyMatchResult(matched = true, score = pathScore)
        } else {
            FuzzyMatchResult(matched = false, score = 0)
        }
    }

    private fun scoreAgainstName(
        token: String,
        rawName: String,
        nameLower: String
    ): Int {
        val tLen = token.length
        val nLen = nameLower.length
        if (nLen == 0) return 0

        // 1. Exact full name
        if (nameLower == token) {
            return 10_500
        }

        // 2. Exact stem (without extension)
        val dotIdx = nameLower.lastIndexOf('.')
        val stemLen = if (dotIdx > 0) dotIdx else nLen
        if (stemLen == tLen && nameLower.regionMatches(0, token, 0, tLen)) {
            return 10_000
        }

        // 3. Name prefix
        if (nameLower.startsWith(token)) {
            val lenPenalty = min(450, nLen - tLen)
            return 8_500 + (500 - lenPenalty)
        }

        // 4. Name substring (fast path before any DP or splitting)
        val subIdx = nameLower.indexOf(token)
        if (subIdx >= 0) {
            val isBoundary = subIdx == 0 ||
                !nameLower[subIdx - 1].isLetterOrDigit() ||
                (subIdx < rawName.length && rawName[subIdx].isUpperCase() && rawName[subIdx - 1].isLowerCase())
            val boundaryBonus = if (isBoundary) 550 else 0
            val posBonus = max(0, 250 - subIdx * 8)
            return 6_500 + boundaryBonus + posBonus
        }

        // 5. Typo-tolerant Optimal String Alignment (Damerau-Levenshtein)
        val maxEdits = editBudgetForLength(tLen)
        if (maxEdits > 0) {
            val tokenMask = asciiMask(token, 0, tLen)
            var bestTypoScore = 0

            // 5a. Full name OSA
            val fullDist = osaDistance(token, 0, tLen, tokenMask, nameLower, 0, nLen, maxEdits)
            if (fullDist in 1..maxEdits) {
                bestTypoScore = max(bestTypoScore, typoScoreForDist(fullDist, maxEdits, bonus = 300))
            }

            // 5b. Stem OSA
            if (dotIdx > 0) {
                val stemDist = osaDistance(token, 0, tLen, tokenMask, nameLower, 0, stemLen, maxEdits)
                if (stemDist in 1..maxEdits) {
                    bestTypoScore = max(bestTypoScore, typoScoreForDist(stemDist, maxEdits, bonus = 240))
                }
            }

            // 5c. Word / camelCase segment OSA (without String allocations)
            bestTypoScore = max(
                bestTypoScore,
                scoreWordSegmentsOsa(token, tLen, tokenMask, rawName, nameLower, maxEdits)
            )

            // 5d. Sliding window inside longer name (e.g., "invocie" in "my_2025_invoice_final.pdf")
            if (bestTypoScore == 0 && nLen > tLen + maxEdits) {
                bestTypoScore = scoreSlidingWindowsOsa(
                    token = token,
                    tLen = tLen,
                    tokenMask = tokenMask,
                    target = nameLower,
                    startOffset = 0,
                    targetLen = nLen,
                    maxEdits = maxEdits,
                    baseBonus = 40
                )
            }

            if (bestTypoScore > 0) {
                return bestTypoScore
            }
        }

        // 6. Ordered subsequence fallback (camelCase / word boundary boosted)
        if (tLen >= 2) {
            val subseqScore = scoreOrderedSubsequence(token, rawName, nameLower)
            if (subseqScore > 0) {
                return subseqScore
            }
        }

        return 0
    }

    private fun scoreAgainstPath(token: String, pathLower: String): Int {
        if (pathLower.isEmpty()) return 0

        // Substring anywhere in normalized path
        val idx = pathLower.indexOf(token)
        if (idx >= 0) {
            val atSegStart = idx == 0 || pathLower[idx - 1] == '/'
            return if (atSegStart) 1_750 else 1_450
        }

        // Evaluate individual path segments (typo + subsequence)
        val maxEdits = editBudgetForLength(token.length)
        val tokenMask = if (maxEdits > 0) asciiMask(token, 0, token.length) else 0L

        var best = 0
        var segStart = 0
        val pLen = pathLower.length
        while (segStart < pLen) {
            var segEnd = pathLower.indexOf('/', segStart)
            if (segEnd < 0) segEnd = pLen
            val segLen = segEnd - segStart
            if (segLen > 0) {
                if (maxEdits > 0) {
                    val dist = osaDistance(token, 0, token.length, tokenMask, pathLower, segStart, segLen, maxEdits)
                    if (dist in 0..maxEdits) {
                        val s = 1_650 - dist * 200
                        if (s > best) best = s
                    } else if (segLen > token.length + maxEdits) {
                        val win = scoreSlidingWindowsOsa(
                            token = token,
                            tLen = token.length,
                            tokenMask = tokenMask,
                            target = pathLower,
                            startOffset = segStart,
                            targetLen = segLen,
                            maxEdits = maxEdits,
                            baseBonus = 0
                        )
                        if (win > 0) {
                            val mapped = if (win >= 4_500) 1_400 else 1_150
                            if (mapped > best) best = mapped
                        }
                    }
                }
                if (best == 0 && token.length >= 2) {
                    if (isSubsequenceRange(token, pathLower, segStart, segLen)) {
                        best = 1_050
                    }
                }
            }
            segStart = segEnd + 1
        }
        return best
    }

    private fun scoreSlashPathToken(
        token: String,
        rawName: String,
        nameLower: String,
        pathLower: String
    ): FuzzyMatchResult {
        val cleanToken = token.trim('/')
        if (cleanToken.isEmpty()) {
            return FuzzyMatchResult(matched = true, score = 1)
        }

        // Direct contiguous path substring match (e.g. "arca/readme" in ".../arca/readme.md")
        val directIdx = pathLower.indexOf(cleanToken)
        if (directIdx >= 0) {
            val atBoundary = directIdx == 0 || pathLower[directIdx - 1] == '/'
            val endsAtName = directIdx + cleanToken.length == pathLower.length ||
                pathLower.endsWith(nameLower) && directIdx + cleanToken.length >= pathLower.length - nameLower.length
            val score = 2_200 + (if (atBoundary) 150 else 0) + (if (endsAtName) 100 else 0)
            return FuzzyMatchResult(matched = true, score = score)
        }

        val qParts = cleanToken.split('/').filter { it.isNotEmpty() }
        val pParts = pathLower.split('/').filter { it.isNotEmpty() }
        if (qParts.isEmpty() || pParts.isEmpty()) {
            return FuzzyMatchResult(matched = false, score = 0)
        }

        var pIdx = 0
        var lastMatchedPIdx = -1
        var contiguousCount = 0
        var partScoreSum = 0

        for ((qi, qPart) in qParts.withIndex()) {
            var foundIdx = -1
            var foundScore = 0
            for (pi in pIdx until pParts.size) {
                val pSeg = pParts[pi]
                val segScore = scorePathPartMatch(
                    qPart = qPart,
                    pSeg = pSeg,
                    isLastSeg = (pi == pParts.lastIndex),
                    rawName = rawName,
                    nameLower = nameLower
                )
                if (segScore > 0) {
                    foundIdx = pi
                    foundScore = segScore
                    break
                }
            }
            if (foundIdx < 0) {
                return FuzzyMatchResult(matched = false, score = 0)
            }
            if (qi > 0 && foundIdx == lastMatchedPIdx + 1) {
                contiguousCount++
            }
            lastMatchedPIdx = foundIdx
            pIdx = foundIdx + 1
            partScoreSum += foundScore
        }

        val avgPart = partScoreSum / qParts.size
        val contiguityBonus = contiguousCount * 80
        val tailBonus = if (lastMatchedPIdx == pParts.lastIndex) 200 else 0
        val finalScore = (1_400 + avgPart / 10 + contiguityBonus + tailBonus).coerceIn(1_000, 2_490)
        return FuzzyMatchResult(matched = true, score = finalScore)
    }

    private fun scorePathPartMatch(
        qPart: String,
        pSeg: String,
        isLastSeg: Boolean,
        rawName: String,
        nameLower: String
    ): Int {
        if (isLastSeg && pSeg == nameLower) {
            return scoreAgainstName(qPart, rawName, nameLower)
        }
        if (pSeg == qPart) return 10_000
        if (pSeg.startsWith(qPart)) return 8_500
        if (pSeg.contains(qPart)) return 6_500
        val maxEdits = editBudgetForLength(qPart.length)
        if (maxEdits > 0) {
            val mask = asciiMask(qPart, 0, qPart.length)
            val dist = osaDistance(qPart, 0, qPart.length, mask, pSeg, 0, pSeg.length, maxEdits)
            if (dist in 1..maxEdits) {
                return typoScoreForDist(dist, maxEdits, bonus = 0)
            }
        }
        if (qPart.length >= 2 && isSubsequenceRange(qPart, pSeg, 0, pSeg.length)) {
            return 2_500
        }
        return 0
    }

    private fun scoreWildcardToken(
        pattern: String,
        nameLower: String,
        pathLower: String
    ): FuzzyMatchResult {
        val globBody = compileGlobBody(pattern)
        val fullRegex = Regex("^$globBody$")
        if (fullRegex.matches(nameLower)) {
            return FuzzyMatchResult(matched = true, score = 9_100)
        }
        if ('/' in pattern) {
            if (fullRegex.matches(pathLower)) {
                return FuzzyMatchResult(matched = true, score = 2_400)
            }
            if (!pattern.startsWith('/')) {
                val suffixRegex = Regex("(?:^|/)$globBody$")
                if (suffixRegex.containsMatchIn(pathLower)) {
                    return FuzzyMatchResult(matched = true, score = 2_300)
                }
            }
            return FuzzyMatchResult(matched = false, score = 0)
        }
        // Match wildcard against any path segment
        var start = 0
        while (start < pathLower.length) {
            val end = pathLower.indexOf('/', start).let { if (it < 0) pathLower.length else it }
            if (end > start && fullRegex.matches(pathLower.subSequence(start, end))) {
                return FuzzyMatchResult(matched = true, score = 1_800)
            }
            start = end + 1
        }
        if (fullRegex.matches(pathLower)) {
            return FuzzyMatchResult(matched = true, score = 1_400)
        }
        return FuzzyMatchResult(matched = false, score = 0)
    }

    private fun compileGlobBody(glob: String): String {
        val sb = StringBuilder(glob.length * 2)
        for (ch in glob) {
            when (ch) {
                '*' -> sb.append(".*")
                '?' -> sb.append('.')
                '.', '+', '(', ')', '[', ']', '{', '}', '^', '$', '|', '\\' -> sb.append('\\').append(ch)
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun scoreWordSegmentsOsa(
        token: String,
        tLen: Int,
        tokenMask: Long,
        rawName: String,
        nameLower: String,
        maxEdits: Int
    ): Int {
        val nLen = nameLower.length
        var best = 0
        var segStart = -1

        for (i in 0..nLen) {
            val isEnd = i == nLen
            val ch = if (!isEnd) nameLower[i] else '\u0000'
            val isWordChar = !isEnd && ch.isLetterOrDigit()
            val isCamelSplit = !isEnd &&
                segStart >= 0 &&
                i > segStart &&
                i < rawName.length &&
                rawName[i].isUpperCase() &&
                rawName[i - 1].isLowerCase()

            if (!isWordChar || isCamelSplit) {
                if (segStart >= 0) {
                    val segLen = i - segStart
                    if (segLen > 0) {
                        val dist = osaDistance(token, 0, tLen, tokenMask, nameLower, segStart, segLen, maxEdits)
                        if (dist in 0..maxEdits) {
                            val score = if (dist == 0) 5_800 else typoScoreForDist(dist, maxEdits, bonus = 150)
                            if (score > best) best = score
                        } else if (segLen > tLen + maxEdits) {
                            val win = scoreSlidingWindowsOsa(
                                token = token,
                                tLen = tLen,
                                tokenMask = tokenMask,
                                target = nameLower,
                                startOffset = segStart,
                                targetLen = segLen,
                                maxEdits = maxEdits,
                                baseBonus = 80
                            )
                            if (win > best) best = win
                        }
                    }
                    segStart = if (isWordChar) i else -1
                } else if (isWordChar) {
                    segStart = i
                }
            } else if (segStart < 0) {
                segStart = i
            }
        }
        return best
    }

    private fun scoreSlidingWindowsOsa(
        token: String,
        tLen: Int,
        tokenMask: Long,
        target: String,
        startOffset: Int,
        targetLen: Int,
        maxEdits: Int,
        baseBonus: Int
    ): Int {
        if (tLen > MAX_OSA_LEN || targetLen <= tLen) return 0
        val minW = max(1, tLen - maxEdits)
        val maxW = min(targetLen, tLen + maxEdits)
        var bestDist = Int.MAX_VALUE
        var bestStart = 0

        for (pos in 0 until targetLen) {
            val remaining = targetLen - pos
            if (remaining < minW) break
            val hiW = min(maxW, remaining)
            for (w in minW..hiW) {
                val dist = osaDistance(
                    token, 0, tLen, tokenMask,
                    target, startOffset + pos, w,
                    min(maxEdits, bestDist - 1)
                )
                if (dist in 0..maxEdits && dist < bestDist) {
                    bestDist = dist
                    bestStart = pos
                    if (bestDist == 1) {
                        val boundaryBonus = if (pos == 0 || !target[startOffset + pos - 1].isLetterOrDigit()) 120 else 0
                        return typoScoreForDist(1, maxEdits, bonus = baseBonus + boundaryBonus)
                    }
                }
            }
        }
        return if (bestDist <= maxEdits) {
            val boundaryBonus = if (bestStart == 0 || !target[startOffset + bestStart - 1].isLetterOrDigit()) 100 else 0
            typoScoreForDist(bestDist, maxEdits, bonus = baseBonus + boundaryBonus)
        } else {
            0
        }
    }

    private fun scoreOrderedSubsequence(
        token: String,
        rawName: String,
        nameLower: String
    ): Int {
        val tLen = token.length
        val nLen = nameLower.length
        if (tLen > nLen) return 0

        var qi = 0
        var boundaryHits = 0
        var contiguousHits = 0
        var lastMatchIdx = -2

        for (i in 0 until nLen) {
            if (nameLower[i] == token[qi]) {
                val isBoundary = i == 0 ||
                    !nameLower[i - 1].isLetterOrDigit() ||
                    (i < rawName.length && rawName[i].isUpperCase() && rawName[i - 1].isLowerCase())
                if (isBoundary) boundaryHits++
                if (i == lastMatchIdx + 1) contiguousHits++
                lastMatchIdx = i
                qi++
                if (qi == tLen) {
                    val boundaryScore = (boundaryHits * 450) / tLen
                    val contiguityScore = (contiguousHits * 200) / tLen
                    val lengthPenalty = min(200, (nLen - tLen) * 3)
                    return (2_550 + boundaryScore + contiguityScore + (200 - lengthPenalty)).coerceIn(2_500, 3_350)
                }
            }
        }
        return 0
    }

    private fun isSubsequenceRange(
        token: String,
        target: String,
        start: Int,
        len: Int
    ): Boolean {
        val tLen = token.length
        if (tLen > len) return false
        var qi = 0
        val end = start + len
        for (i in start until end) {
            if (target[i] == token[qi]) {
                qi++
                if (qi == tLen) return true
            }
        }
        return false
    }

    private fun editBudgetForLength(len: Int): Int = when {
        len <= 2 -> 0
        len <= 5 -> 1
        len <= 9 -> 2
        else -> min(3, len / 4)
    }

    private fun typoScoreForDist(dist: Int, maxEdits: Int, bonus: Int): Int {
        return when (dist) {
            0 -> 5_600 + bonus
            1 -> 4_700 + bonus
            2 -> 3_600 + bonus - (maxEdits * 20)
            else -> 2_900 + bonus
        }
    }

    /**
     * Computes Optimal String Alignment (restricted Damerau-Levenshtein) distance using flat
     * preallocated IntArray rows with length-difference, bitmask-overlap, and early-row-min pruning.
     * Returns -1 if distance exceeds [maxEdits].
     */
    private fun osaDistance(
        a: String,
        aOff: Int,
        aLen: Int,
        aMask: Long,
        b: String,
        bOff: Int,
        bLen: Int,
        maxEdits: Int
    ): Int {
        if (maxEdits < 0) return -1
        if (aLen > MAX_OSA_LEN || bLen > MAX_OSA_LEN) return -1
        if (abs(aLen - bLen) > maxEdits) return -1

        // Fast bitmask overlap precheck (only if both strings are pure ASCII)
        if (aMask >= 0L) {
            val bMask = asciiMask(b, bOff, bLen)
            if (bMask >= 0L) {
                val missingFromB = (aMask and bMask.inv()).countOneBits()
                val missingFromA = (bMask and aMask.inv()).countOneBits()
                if (max(missingFromB, missingFromA) > maxEdits) {
                    return -1
                }
            }
        }

        if (aLen == 0) return if (bLen <= maxEdits) bLen else -1
        if (bLen == 0) return if (aLen <= maxEdits) aLen else -1

        val scratch = scratchLocal.get() ?: OsaScratch().also { scratchLocal.set(it) }
        var prevPrev = scratch.prevPrev
        var prev = scratch.prev
        var curr = scratch.curr

        for (j in 0..bLen) {
            prev[j] = j
        }

        for (i in 1..aLen) {
            curr[0] = i
            var rowMin = curr[0]
            val ai = a[aOff + i - 1]
            val aiPrev = if (i > 1) a[aOff + i - 2] else '\u0000'

            for (j in 1..bLen) {
                val bj = b[bOff + j - 1]
                val cost = if (ai == bj) 0 else 1
                var d = prev[j] + 1 // deletion
                val ins = curr[j - 1] + 1 // insertion
                if (ins < d) d = ins
                val sub = prev[j - 1] + cost // substitution
                if (sub < d) d = sub

                if (i > 1 && j > 1 && ai == b[bOff + j - 2] && aiPrev == bj) {
                    val trans = prevPrev[j - 2] + 1
                    if (trans < d) d = trans
                }

                curr[j] = d
                if (d < rowMin) rowMin = d
            }

            if (rowMin > maxEdits) {
                return -1
            }

            // Rotate rows: prevPrev <- prev, prev <- curr, curr <- prevPrev
            val tmp = prevPrev
            prevPrev = prev
            prev = curr
            curr = tmp
        }

        // Preserve rotated array refs back into scratch
        scratch.prevPrev = prevPrev
        scratch.prev = prev
        scratch.curr = curr

        val res = prev[bLen]
        return if (res <= maxEdits) res else -1
    }

    /**
     * Builds a 64-bit character-presence mask for lowercase ASCII letters, digits, and common
     * filename separators. Returns -1L if a non-ASCII character is encountered so the caller
     * falls back safely without pruning.
     */
    private fun asciiMask(s: String, offset: Int, len: Int): Long {
        var mask = 0L
        val end = offset + len
        for (i in offset until end) {
            val ch = s[i]
            val bit = when (ch) {
                in 'a'..'z' -> ch - 'a' // 0..25
                in '0'..'9' -> 26 + (ch - '0') // 26..35
                '_' -> 36
                '-' -> 37
                '.' -> 38
                ' ' -> 39
                else -> if (ch.code < 128) 40 + (ch.code % 23) else return -1L
            }
            mask = mask or (1L shl bit)
        }
        return mask
    }

    private val WHITESPACE_REGEX = Regex("\\s+")
}
