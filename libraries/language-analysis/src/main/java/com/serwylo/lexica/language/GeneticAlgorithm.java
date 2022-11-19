package com.serwylo.lexica.language;

import com.serwylo.lexica.game.Board;
import com.serwylo.lexica.game.CharProbGenerator;
import com.serwylo.lexica.lang.Language;
import com.serwylo.lexica.trie.util.LetterFrequency;

import org.apache.commons.math3.stat.descriptive.SummaryStatistics;
import org.jetbrains.annotations.NotNull;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class GeneticAlgorithm extends BoardGenParameterSearch {

    private static final int NUM_OF_FITTEST_TO_COPY = 1;

    /**
     * In case a run gets stuck in a local optimum that it can't break out of, start an entire
     * fresh run with new random genomes this many times.
     */
    private static final int SEPARATE_RUNS = 5;
    private static final int ITERATIONS = 1000;
    private static final int NUM_OF_GENOMES = 20;
    private static final double RATE_OF_MUTATION = 0.05;
    private static final double RATE_OF_NEW_RANDOM_GENOMES = 0.05;
    private static final int MAX_BEST_TO_KEEP = NUM_OF_GENOMES / 4;
    private static final boolean PENALISE_INFREQUENT_LETTERS = false;

    @Override
    GenomeBase singleRun(File trieDir, File dictionaryDir, File outputDir, Language language) throws IOException, InterruptedException {
        return generateProbabilityDistribution(trieDir, dictionaryDir, language);
    }

    @Override
    int numRuns() {
        return SEPARATE_RUNS;
    }

    protected Genome generateProbabilityDistribution(File trieDir, File dictionaryDir, Language language) throws IOException, InterruptedException {
        List<Genome> currentPopulation = new ArrayList<>();
        for (int genomeNum = 0; genomeNum < NUM_OF_GENOMES; genomeNum++) {
            currentPopulation.add(Genome.createRandom(trieDir, dictionaryDir, language));
        }

        sortInPlaceByFitness(currentPopulation);

        for (int iteration = 0; iteration < ITERATIONS; iteration++) {

            List<Genome> nextPopulation = new ArrayList<>(currentPopulation.size());

            SummaryStatistics stats = summariseGenomeScores(currentPopulation);
            for (Genome genome : currentPopulation) {
                // Add the best scoring genome straight into the new population
                if ((int) genome.getFitness().getScore() == (int) stats.getMax() && nextPopulation.size() < MAX_BEST_TO_KEEP) {
                    nextPopulation.add(genome);
                }
            }

            while (nextPopulation.size() < currentPopulation.size()) {
                // 10% of the time throw in a new random genome to refresh the population.
                if (Math.random() < 0.1) {
                    nextPopulation.add(Genome.createRandom(trieDir, dictionaryDir, language));
                } else {
                    Genome mother = selectByFitness(currentPopulation);
                    Genome father = selectByFitness(currentPopulation);
                    nextPopulation.add(mother.breedWith(dictionaryDir, father));
                }
            }

            sortInPlaceByFitness(nextPopulation);

            Fitness best = nextPopulation.get(nextPopulation.size() - 1).getFitness();

            System.out.println("Iteration: " + (iteration + 1) + " (" + (int) best.getScore() + ") [" + best + "]");

            currentPopulation = nextPopulation;
        }

        return currentPopulation.get(currentPopulation.size() - 1);
    }

    private static SummaryStatistics summariseGenomeScores(List<Genome> genomes) throws IOException {
        SummaryStatistics stats = new SummaryStatistics();
        for (Genome genome : genomes) {
            stats.addValue(genome.getFitness().getScore());
        }
        return stats;
    }

    private static Genome selectByFitness(List<Genome> genomes) throws IOException {
        double total = 0;
        for (Genome genome : genomes) {
            total += genome.getFitness().getScore();
        }

        double selection = Math.random() * total;

        double tally = 0;
        for (Genome genome : genomes) {
            tally += genome.getFitness().getScore();
            if (tally > selection) {
                return genome;
            }
        }

        throw new IllegalStateException("Should have chosen one of the genomes, but didn't.");
    }

    static class Gene {

        public static Gene createRandom(String letter, LetterFrequency frequencies) {
            int initialMax = PENALISE_INFREQUENT_LETTERS
                    ? (int)( (double)frequencies.getTotalCountForLetter(letter) / frequencies.getMaxCount() * 99)
                    : 99;

            int currentCount = (int) (Math.random() * Math.max(initialMax, 10)) + 1; // 1 to [max|99] inclusive.
            List<Integer> occurrences = new ArrayList<>();

            for (int i = 1; i <= frequencies.getCountsForLetter(letter).size(); i++) {
                occurrences.add(currentCount);
                int max = Math.max(0, currentCount - (i * 10));
                currentCount = Math.max(1, (int) (Math.random() * max));
            }

            return new Gene(letter, occurrences);
        }

        final String letter;
        final List<Integer> occurrences;

        public Gene(String letter, List<Integer> occurrences) {
            this.letter = letter;
            this.occurrences = occurrences;
        }

        @Override
        public String toString() {
            StringBuilder sb = new StringBuilder();
            sb.append(letter);
            for (int count : occurrences) {
                sb.append(' ').append(count);
            }
            return sb.toString();
        }

    }

    static class Genome extends GenomeBase {

        static Genome createRandom(File trieDir, File dictionaryDir, Language language) throws IOException {
            LetterFrequency letters = getLetterFrequencies(dictionaryDir, language);
            List<Gene> genes = new ArrayList<>(letters.getLetters().size());
            for (String letter : letters.getLetters()) {
                genes.add(Gene.createRandom(letter, letters));
            }

            return new Genome(trieDir, language, genes);
        }


        final List<Gene> genes;
        private String cachedStringRepresentation = null;

        Genome(File trieDir, Language language, List<Gene> genes) {
            super(trieDir, language);
            this.genes = genes;
        }

        public String toString() {
            if (cachedStringRepresentation == null) {
                StringBuilder sb = new StringBuilder(500);
                boolean first = true;
                for (Gene gene : genes) {
                    if (first) {
                        first = false;
                    } else {
                        sb.append('\n');
                    }

                    sb.append(gene.letter);
                    for (Integer occurrence : gene.occurrences) {
                        sb.append(' ');
                        sb.append(occurrence);
                    }
                }
                cachedStringRepresentation = sb.toString();
            }

            return cachedStringRepresentation;
        }

        private CharProbGenerator toCharProbGenerator() {
            return new CharProbGenerator(new ByteArrayInputStream(toString().getBytes()), getLanguage());
        }

        private Fitness cachedFitness = null;

//        Fitness getFitness() throws IOException {
//            if (cachedFitness == null) {
//                cachedFitness = Fitness.calc(trieDir, this, language);
//            }
//
//            return cachedFitness;
//        }

        public Genome breedWith(File dictionaryDir, Genome mate) throws IOException {
            List<Gene> child = new ArrayList<>(genes.size());
            for (int i = 0; i < genes.size(); i++) {
                double random = Math.random();
                if (random < 0.05) {
                    child.add(Gene.createRandom(genes.get(i).letter, getLetterFrequencies(dictionaryDir, getLanguage())));
                } else if (random < 0.5) {
                    child.add(genes.get(i));
                } else {
                    child.add(mate.genes.get(i));
                }
            }
            return new Genome(getTrieDir(), getLanguage(), child);
        }

        @Override
        public void writeToFile(@NotNull Language language, @NotNull File outputDir) throws IOException {
            String fileName = language.getName() + " " + "Min: " + (int) this.getFitness().stats.numWordStats.getMin() + " " + "Mean: " + (int) this.getFitness().stats.numWordStats.getMean() + " " + "Max: " + (int) this.getFitness().stats.numWordStats.getMax() + " " + "SD: " + (int) this.getFitness().stats.numWordStats.getStandardDeviation() + " " + "Score: " + (int) this.getFitness().getScore();

            File output = new File(outputDir, fileName);
            FileWriter writer = new FileWriter(output);
            writer.write("# " + "\n" + "# " + language.getName() + " language letter distributions for Lexica\n" + "# " + "\n" + "# Automatically generated by a genetic algorithm run with " + GeneticAlgorithm.ITERATIONS + " iterations\n" + "#  - Each iteration, " + FITNESS_CALC_BOARDS_TO_GENERATE + " 4 x 4 Lexica boards were generated.\n" + "#  - The fitness function looks at how many words can be played on each of these boards.\n" + "#  - Fitness is defined as \"(Mean * Mean) - (Standard Deviation * Standard Deviation).\n" + "#\n" + "# The goal is boards that on average have a high number of words available (boards with zero or only a small number of words are not good),\n" + "# but the standard deviation is low (some languages tend to result in boards with hundreds of words, which is also not particularly great).\n" + "#\n" + "# Fitness for this probability:\n" + "#   " + this.getFitness().toString() + "\n" + "# " + "\n" + "\n" + this.toString() + "\n");
            writer.close();
        }

        @NotNull
        @Override
        public Board generate4x4Board() {
            return this.toCharProbGenerator().generateFourByFourBoard(null);
        }
    }


}

class ExtendedSummaryStatistics {
    public SummaryStatistics numWordStats = new SummaryStatistics();
    private LinkedList<Set<String>> wordsOfEachRun = new LinkedList<>();
    private Double cachedWordDiversity = null;

    public ExtendedSummaryStatistics() {

    }

    public void addWordCount(int wordCount) {
        numWordStats.addValue(wordCount);
    }

    public void addWordsOfRun(Set<String> words) {
        wordsOfEachRun.add(words);
    }

    public double getWordDiversity() {
        Double ALLOWED_OCCURRENCES = 0.1; // still count a a word as unique if it appears in 10% of all boards or less
        if (cachedWordDiversity == null) {
            HashMap<String, Integer> uniqueWords = new HashMap<>();
            int totalWords = 0;

            for (Set<String> run : wordsOfEachRun) {
                for (String s : run) {
                    if (s.length() > 4) continue;
                    totalWords += 1;
                    uniqueWords.put(s, uniqueWords.getOrDefault(s, 0) + 1);
                }
            }

            int numUniqueWords = 0;
            for (Integer numOfOccurrences : uniqueWords.values()) {
                if (numOfOccurrences <= 1 + Math.floor(wordsOfEachRun.size() * ALLOWED_OCCURRENCES)) {
                    numUniqueWords += numOfOccurrences;
                }
            }

            cachedWordDiversity = (double) numUniqueWords / (double) totalWords;
        }

        return cachedWordDiversity;
    }

}
