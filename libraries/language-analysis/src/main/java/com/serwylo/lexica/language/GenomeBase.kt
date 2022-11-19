package com.serwylo.lexica.language

import com.serwylo.lexica.game.Board
import com.serwylo.lexica.lang.Language
import com.serwylo.lexica.language.BoardGenParameterSearch.Fitness
import java.io.File
import java.io.IOException

abstract class GenomeBase(public val trieDir: File, public val language: Language) {
    private lateinit var cachedFitness: Fitness
    
    @Throws(IOException::class)
    abstract fun writeToFile(language: Language, outputDir: File)
    abstract fun generate4x4Board() : Board

    @Throws(IOException::class)
    fun getFitness(): Fitness {
        if (::cachedFitness.isInitialized) return cachedFitness
        else {
            cachedFitness = BoardGenParameterSearch.Fitness.calc(trieDir, this, language)
            return cachedFitness
        }
    }
}