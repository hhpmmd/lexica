package com.serwylo.lexica.language;

import com.serwylo.lexica.game.Board;
import com.serwylo.lexica.lang.Language;
import com.serwylo.lexica.trie.util.LetterFrequency;

import net.healeys.trie.Solution;
import net.healeys.trie.StringTrie;
import net.healeys.trie.Trie;
import net.healeys.trie.WordFilter;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public abstract class BoardGenParameterSearch {
    static final int FITNESS_CALC_BOARDS_TO_GENERATE = 100;
    /**
     * From experience, it seems that the more we focus on a low standard deviation, the better
     * quality boards we get (as long as the mean number of words is high enough). However, if
     * we weigh the standard deviation too high, then it will always result in boards with a score
     * of zero, which breaks the roulette wheel selection in the next stage. In that case, reduce
     * this to a lower number.
     */
    private static final double FITNESS_CALC_STANDARD_DEVIATION_MULTIPLIER = 2;

    static Map<Language, LetterFrequency> letterFrequencies = new HashMap<>();

    private static String renderBoardToString(Board board) {
        StringBuilder sb = new StringBuilder();
        for (int y = 0; y < board.getWidth(); y++) {
            for (int x = 0; x < board.getWidth(); x++) {
                String value = board.valueAt(x + y * board.getWidth());
                sb.append(value).append("\t");
            }
            sb.append("\n");
            sb.append("\n");
        }
        return sb.toString();
    }

    public void run(File trieDir, File dictionaryDir, File outputDir, Language language) throws IOException, InterruptedException {
        GenomeBase best = null;
        for (int i = 0; i < numRuns(); i++) {
            best = singleRun(trieDir, dictionaryDir, outputDir, language);

            System.out.println(best.getFitness());

            System.out.println("[" + language.getName() + ", run " + (i + 1) + "]");
            System.out.println(best.toString());
            System.out.println("Random board:");
            System.out.println(BoardGenParameterSearch.renderBoardToString(best.generate4x4Board()));
            System.out.println("Random board:");
            System.out.println(BoardGenParameterSearch.renderBoardToString(best.generate4x4Board()));
            System.out.println("Random board:");
            System.out.println(BoardGenParameterSearch.renderBoardToString(best.generate4x4Board()));

            best.writeToFile(language, outputDir);
        }
    }

    abstract int numRuns();
    abstract GenomeBase singleRun(File trieDir, File dictionaryDir, File outputDir, Language language) throws IOException, InterruptedException;

    static LetterFrequency getLetterFrequencies(File dictionaryDir, Language language) throws IOException {
        return getLetterFrequencies(dictionaryDir, language, 1000);
    }

    static LetterFrequency getLetterFrequencies(File dictionaryDir, Language language, int ignoreWordsLongerThan) throws IOException {
        LetterFrequency cachedFrequencies = letterFrequencies.get(language);
        if (cachedFrequencies != null) {
            return cachedFrequencies;
        }

        File dictionaryFile = new File(dictionaryDir, language.getDictionaryFileName());
        InputStream stream = new FileInputStream(dictionaryFile);
        BufferedReader br = new BufferedReader(new InputStreamReader(stream, Charset.forName("UTF-8")));
        LetterFrequency letters = new LetterFrequency(language);

        String line;
        while ((line = br.readLine()) != null) {
            String word = line.toLowerCase(language.getLocale());
            if (word.length() > ignoreWordsLongerThan) continue;
            letters.addWord(word);
        }

        letterFrequencies.put(language, letters);
        return letters;
    }

    static void sortInPlaceByFitness(List<? extends GenomeBase> genomes) throws InterruptedException {

        Collection<Callable<Fitness>> tasks = new ArrayList<>(genomes.size());
        for (GenomeBase genome : genomes) {
            tasks.add(new CalcFitness(genome));
        }
        ExecutorService executor = Executors.newFixedThreadPool(20);
        executor.invokeAll(tasks);
        executor.shutdown();

        Collections.sort(genomes, (lhs, rhs) -> {
            try {
                return (int) (lhs.getFitness().getScore() - rhs.getFitness().getScore());
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        });

    }

    private static class CalcFitness implements Callable<Fitness> {

        private final GenomeBase genome;

        private CalcFitness(GenomeBase genome) {
            this.genome = genome;
        }

        @Override
        public Fitness call() throws Exception {
            return genome.getFitness();
        }
    }

    public static class Fitness {
        final Set<String> languageSymbols;
        final ExtendedSummaryStatistics stats;

        public static Fitness calc(File trieDir, GenomeBase genome, Language language) throws IOException {
            return calc(trieDir, genome, language, FITNESS_CALC_BOARDS_TO_GENERATE);
        }

        public static Fitness calc(File trieDir, GenomeBase genome, Language language, int work) throws IOException {
            return new Fitness(generateStats(trieDir, genome, language, work), language.getAllSymbols());
        }

        private static Map<Language, byte[]> cachedTries = new HashMap<>();

        private static InputStream trieReader(File trieDir, Language language) throws IOException {
            if (!cachedTries.containsKey(language)) {
                byte[] buffer = new byte[1024 * 1024 * 10]; // 10MiB - Needs to be able to fit the largest "words_*.bin file in memory.

                File trieFile = new File(trieDir, language.getTrieFileName());
                InputStream stream = new FileInputStream(trieFile);
                int read = stream.read(buffer);
                byte[] total = new byte[read];
                System.arraycopy(buffer, 0, total, 0, read);
                cachedTries.put(language, total);
            }

            return new ByteArrayInputStream(cachedTries.get(language));
        }

        private static ExtendedSummaryStatistics generateStats(File trieDir, GenomeBase genome, Language language, int iterations) throws IOException {
            int MAX_RE_RUNS = 2;
            ExtendedSummaryStatistics stats = new ExtendedSummaryStatistics(language.getAllSymbols());
            for (int i = 0; i < iterations; i++) {
                for (int j = 1; j <= MAX_RE_RUNS; j++) {
                    Board board = genome.generate4x4Board();
                    InputStream stream = trieReader(trieDir, language);
                    Trie dict = new StringTrie.Deserializer().deserialize(stream, board, language);
                    Map<String, List<Solution>> solutions = dict.solver(board, new WordFilter.MinLength(3));

                    // in the real game, we re-roll boards that contain fewer than 45 solutions up to 5 times.
                    // this is to emulate that behavior, thus to be more tolerant
                    // if we have less that 45 solutions, and re-runs left, re-run
                    // note that this does not select the best version found if multiple are below 45 solutions
                    if (solutions.size() < 45 && j < MAX_RE_RUNS) continue;
                    stats.addWordCount(solutions.size());
                    stats.addSolutionsOfRun(solutions);
                    stats.addBoard(board);
                    break;
                }

            }
            return stats;
        }

        Fitness(ExtendedSummaryStatistics stats, Set<String> languageSymbols) {
            this.stats = stats;
            this.languageSymbols = languageSymbols;
        }

        double getScoreOriginal() {
            return Math.max(1, stats.numWordStats.getMean() * stats.numWordStats.getMean() - stats.numWordStats.getStandardDeviation() * stats.numWordStats.getStandardDeviation() * FITNESS_CALC_STANDARD_DEVIATION_MULTIPLIER);
        }

        double getScore() {
            double baseScore = stats.getAboveGoalScore(200);
            double word_diversity = stats.getWordDiversity();
            double letter_div_boards = stats.getLetterDiversityBoards();
            double letter_div_words = stats.getLetterDiversityWords().component2()*3;
            double dropoutScore = stats.getDropoutScore();
            double sum = 7*baseScore + letter_div_boards/4 + letter_div_words + word_diversity + dropoutScore/2;
//            double sum = baseScore;
            return Math.max(1, sum);
        }

        private String cachedStringRepresentation = null;

        public String toString() {
            if (cachedStringRepresentation == null) {
                cachedStringRepresentation = "Min: " + (int) stats.numWordStats.getMin() + ", mean: " + (int) stats.numWordStats.getMean() + ", max: " + (int) stats.numWordStats.getMax() + ", stddev: " + (int) stats.numWordStats.getStandardDeviation() + ", word_diversity: " + stats.getWordDiversity() + ", ldiv_words: " + stats.getLetterDiversityWords() + ", ldiv_boards: " + stats.getLetterDiversityBoards() + ", dropout_score: " + stats.getDropoutScore() + ", score: " + (int) getScore();
            }

            return cachedStringRepresentation;
        }
    }
}
