package com.serwylo.lexica.language

import com.serwylo.lexica.game.Board
import net.healeys.trie.Solution
import org.apache.commons.math3.stat.descriptive.SummaryStatistics
import java.util.*
import kotlin.collections.HashMap
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal class ExtendedSummaryStatistics(private val allLangSymbols: Set<String>) {
    @JvmField
    var numWordStats = SummaryStatistics()
    private val solutionsOfEachRun = LinkedList<Map<String, List<Solution>>>()
    private val boardsOfEachRun = LinkedList<Board>()
    private var cachedWordDiversity: Double? = null
    private var cachedLetterDiversityBoards: Double? = null
    private var cachedLetterDiversityWords: Double? = null
    private var cachedLetterDiversityWordsHighRes: Double? = null
    private var cachedDropoutScore: Double? = null
    private var numWordList = LinkedList<Int>()

    fun addWordCount(wordCount: Int) {
        numWordStats.addValue(wordCount.toDouble())
        numWordList.add(wordCount)
    }

    fun addSolutionsOfRun(solutions: MutableMap<String, MutableList<Solution>>) {
        solutionsOfEachRun.add(solutions)
    }

    fun addBoard(board: Board) {
        boardsOfEachRun.add(board)
    }

    private val wordsOfEachRun: List<Set<String>>
        get() {
            return solutionsOfEachRun.map { it.keys }
        }

    // still count a a word as unique if it appears in 10% of all boards or less
    val wordDiversity: Double
        get() {
            if (cachedWordDiversity != null) {
                return cachedWordDiversity as Double
            }
            val ALLOWED_OCCURRENCES = 0.1 // still count a word as unique if it appears in 10% of all boards or less
            val uniqueWords = HashMap<String, Int>()
            var totalWords = 0
            for (run in wordsOfEachRun) {
                for (word in run) {
                    if (word.length > 5) continue // only look at the diversity of three and four letter words - the words most people actually find
                    totalWords += 1
                    uniqueWords[word] = uniqueWords.getOrDefault(word, 0) + 1
                }
            }
            var numUniqueWords = 0
            for (numOfOccurrences in uniqueWords.values) {
                if (numOfOccurrences <= 1 + Math.floor(wordsOfEachRun.size * ALLOWED_OCCURRENCES)) {
                    numUniqueWords += numOfOccurrences
                }
            }
            cachedWordDiversity = (100*numUniqueWords.toDouble() / totalWords.toDouble()).roundToInt().toDouble()
            return cachedWordDiversity!!
        }

    val letterDiversityWords: Pair<Double, Double>
        get() {
            if (cachedLetterDiversityWords != null && cachedLetterDiversityWordsHighRes != null) {
                return Pair(cachedLetterDiversityWords!!, cachedLetterDiversityWordsHighRes!!)
            }

            val MIN_OCCURRENCES = 0.05 // don't count a letter as occurring if in less than 5% of words
            val letterCountsInWords = HashMap<String, Int>()
            for (s in allLangSymbols) {
                letterCountsInWords[s] = 0
            }
            for (words in wordsOfEachRun) {
                for (word in words) {
                    for (key in letterCountsInWords.keys) {
                        if (word.contains(key)) {
                            letterCountsInWords[key] = letterCountsInWords[key]!! + 1
                        }
                    }
                }
            }
            val mean = letterCountsInWords.values.sum().toDouble() / letterCountsInWords.size
            val std = sqrt(letterCountsInWords.values.sumByDouble { (it - mean).pow(2) }.div(letterCountsInWords.size-1))

            val totalWords = wordsOfEachRun.sumBy { it.size }
            val threshold = totalWords * MIN_OCCURRENCES

            cachedLetterDiversityWords = 100 - letterCountsInWords
                    .count { it.value < totalWords * MIN_OCCURRENCES }
                    .times(100)
                    .div(allLangSymbols.size).toDouble()


            val divisor = threshold * threshold * letterCountsInWords.size
            cachedLetterDiversityWordsHighRes = 100 - letterCountsInWords
                    .map { threshold - it.value }
                    .filter { it > 0 } // only cases where value is below threshold
                    .map { it*it }
                    .sum()
                    .div(divisor)
                    .times(100)
            return Pair(cachedLetterDiversityWords!!, cachedLetterDiversityWordsHighRes!!)
        }

    val letterDiversityBoards: Double
        get() {
            if (cachedLetterDiversityBoards != null) {
                return cachedLetterDiversityBoards!!
            }

            val MIN_OCCURRENCES = 0.05 // don't count a letter as occurring if in less than 5% of boards
            val letterCountsInBoards = HashMap<String, Int>()
            for (s in allLangSymbols) {
                letterCountsInBoards[s] = 0
            }
            for (board in boardsOfEachRun) {
                for (field in board.letters) {
                    letterCountsInBoards[field] = letterCountsInBoards[field]!! + 1
                }
            }
            val mean = letterCountsInBoards.values.sum().toDouble() / letterCountsInBoards.size
            val std = sqrt(letterCountsInBoards.values.sumByDouble { (it - mean).pow(2) }.div(letterCountsInBoards.size-1))
//            cachedLetterDiversityBoards = std
            cachedLetterDiversityBoards = 100 - letterCountsInBoards.count { it.value < boardsOfEachRun.size * MIN_OCCURRENCES }.times(100).div(allLangSymbols.size).toDouble()
            return cachedLetterDiversityBoards!!
        }

    /**
     * Calculates the maximum percentage of words which all depend on one field of their board.
     * Returns the mean of these percentages.
     * Low could be seen as better, because it means more variety
     */
    val dropoutScore: Double
        get() {
            if (cachedDropoutScore != null) {
                return cachedDropoutScore!!
            }
            var maxOfEachRun = mutableListOf<Double>()

            for (solutions in solutionsOfEachRun.filter { it.isNotEmpty() }) {
                val wordDependenciesOnExactFields: Map<String, Set<Int>> =
                        solutions.mapValues { it.value.map { it.positions.toSet() }.reduce {s1, s2 -> s1.intersect(s2)} }

                val wordDependenciesOnFieldIndex: Map<Int, Double> =
                        (0..boardsOfEachRun.first.size).associateWith { wordDependenciesOnExactFields.values.count { set -> it in set }.toDouble().div(solutions.size) }

                wordDependenciesOnFieldIndex.values.maxOrNull()?.let { maxOfEachRun.add(it) }

            }

            cachedDropoutScore = 100 - (100*maxOfEachRun.sum() / maxOfEachRun.size).roundToInt().toDouble()

            return cachedDropoutScore!!
        }


    /**
     * Returns the squared sum of differences of words per board to the goal value
     * Mapped between 0 and 1000 (1000 being the best)
     */
    fun getAboveGoalScore(GOAL: Int) : Double {
        val fullPoints = numWordList.size*GOAL*GOAL
        return 1000*( fullPoints - numWordList.map { GOAL - min(it, GOAL) }.map { it*it }.sum() ).div(fullPoints.toDouble())
    }
}