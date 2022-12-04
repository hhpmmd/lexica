/*
 *  Copyright (C) 2008-2009 Rev. Johnny Healey <rev.null@gmail.com>
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  This program is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.serwylo.lexica.game;

import com.serwylo.lexica.lang.Language;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public class CharProbGeneratorWithLongings {
    @SuppressWarnings("unused")
    private static final String TAG = "CharProbGeneratorWithLongings";
    public static final String LONGING_CHAR = "♡";
//    private final ArrayList<ProbabilityQueue> charProbs;
    private final HashMap<String, ProbabilityQueue> charProbs;
    private final HashMap<Integer, String> charProbsIndexToLetter;
    private HashMap<String, Longing> longingMap = new HashMap<String, Longing>();

    public CharProbGeneratorWithLongings(InputStream letterSource, Language language) {

        BufferedReader br = new BufferedReader(new InputStreamReader(letterSource));

        charProbs = new HashMap<>();
        charProbsIndexToLetter = new HashMap<>();

        try {
            for (String line = br.readLine(); line != null; line = br.readLine()) {
                // Allow for some comments and spacing. Ignore any empty lines or those starting with '#'.
                if (line.length() == 0 || line.charAt(0) == '#') {
                    continue;
                }

                String longings = null;
                if (line.contains(LONGING_CHAR)) {
                    String[] parts = line.split(LONGING_CHAR + " ");
                    line = parts[0];
                    longings = parts[1];
                }

                String[] chunks = line.toLowerCase(language.getLocale()).split(" ");


                ProbabilityQueue pq = new ProbabilityQueue(language.applyMandatorySuffix(chunks[0]));
                for (int i = 1; i < chunks.length; i++) {
                    pq.addProb(Integer.parseInt(chunks[i]));
                }

                charProbsIndexToLetter.put(charProbs.size(), pq.letter);
                charProbs.put(pq.letter, pq);


                if (longings != null) {
                    String[] longParts = longings.split(" ");
                    int power = Integer.parseInt(longParts[0]);
                    Set<String> subjects = new HashSet(List.of(Arrays.copyOfRange(longParts, 1, longParts.length)));
                    longingMap.put(pq.letter, new Longing(power, subjects, 0.33));
                }
            }
        } catch (Exception e) {
//             Log.e(TAG,"READING INPUT",e);
            // Checked exceptions considered harmful.
        }

    }

    public Map<String, List<Integer>> getDistribution() {
        Map<String, List<Integer>> dist = new HashMap<>();
        for (ProbabilityQueue p : charProbs.values()) {
            dist.put(p.letter, new ArrayList<>(p.probQueue));
        }
        return dist;
    }

    public List<String> getAlphabet() {
        List<String> letters = new ArrayList<>(charProbs.size());
        for (ProbabilityQueue prob : charProbs.values()) {
            letters.add(prob.letter);
        }
        return Collections.unmodifiableList(letters);
    }

    public FourByFourBoard generateFourByFourBoard(BoardSeed boardSeed) {
        if (boardSeed == null) return generateFourByFourBoard(new Random().nextLong());
        else if (boardSeed.letters != null) return new FourByFourBoard(boardSeed.letters);
        else if (boardSeed.seed != null) return generateFourByFourBoard(boardSeed.seed);
        else return generateFourByFourBoard(new Random().nextLong());
    }

    public FourByFourBoard generateFourByFourBoard(long seed) {
        return new FourByFourBoard(generateBoard(4, 4, seed));
    }

    public FiveByFiveBoard generateFiveByFiveBoard(BoardSeed boardSeed) {
        if (boardSeed == null) return generateFiveByFiveBoard(new Random().nextLong());
        else if (boardSeed.letters != null) return new FiveByFiveBoard(boardSeed.letters);
        else if (boardSeed.seed != null) return generateFiveByFiveBoard(boardSeed.seed);
        else return generateFiveByFiveBoard(new Random().nextLong());
    }

    public FiveByFiveBoard generateFiveByFiveBoard(long seed) {
        return new FiveByFiveBoard(generateBoard(5, 5, seed));
    }

    public SixBySixBoard generateSixBySixBoard(BoardSeed boardSeed) {
        if (boardSeed == null) return generateSixBySixBoard(new Random().nextLong());
        else if (boardSeed.letters != null) return new SixBySixBoard(boardSeed.letters);
        else if (boardSeed.seed != null) return generateSixBySixBoard(boardSeed.seed);
        else return generateSixBySixBoard(new Random().nextLong());
    }

    public SixBySixBoard generateSixBySixBoard(long seed) {
        return new SixBySixBoard(generateBoard(6, 6, seed));
    }

    private String[] generateBoard(int width, int height, long seed) {
        int size = width*height;
        int total = 0;
        for (Map.Entry<String, ProbabilityQueue> entry : charProbs.entrySet()) {
            total += entry.getValue().peekProb();
        }

        Random rng = new Random(seed);

        Field[] field = Field.Companion.generateConnectedField(width, height);

        // shuffle the indices, order matters now that there are longings / neighbour-effects
        Integer[] shuffledIndicies = new Integer[size];
        for (int i=0; i<size;i++){
            shuffledIndicies[i] = i;
        }
        for (int to = size-1; to > 0; to--) {
            int from = rng.nextInt(to);
            Integer tmp = shuffledIndicies[to];
            shuffledIndicies[to] = shuffledIndicies[from];
            shuffledIndicies[from] = tmp;
        }

        //set some longings for the first fifth of the fields
        int THRESHOLD = 55;
        HashMap<String, Integer> lettersBelowThreshold = new HashMap<>();
        int totalBelowThreshold = 0;
        for (Map.Entry<String, ProbabilityQueue> entry : charProbs.entrySet()) {
            if (entry.getValue().peekProb() <= THRESHOLD) {
                totalBelowThreshold += entry.getValue().peekProb();
                lettersBelowThreshold.put(entry.getKey(), entry.getValue().peekProb());
            }
        }

        for (int iter = 0; iter < (size/5); iter++) {
            if (lettersBelowThreshold.size() == 0) break;

            Integer idx = shuffledIndicies[iter];
            Field fieldToDraw = field[idx];

            int remaining = rng.nextInt(totalBelowThreshold);


            String newLonging = null;
            for (Map.Entry<String, Integer> entry : lettersBelowThreshold.entrySet()) {
                remaining -= entry.getValue();
                if (entry.getValue() > 0 && remaining <= 0) {
                    newLonging = entry.getKey();
                    break;
                }
            }
            HashSet<String> set = new HashSet<>();
            set.add(newLonging);
            fieldToDraw.setLonging(new Longing(100, set, 1.0));

            totalBelowThreshold -= lettersBelowThreshold.get(newLonging);
            lettersBelowThreshold.remove(newLonging);
        }


        // draw the letters
        for (int iter = 0; iter < size; iter++) {
            Integer idx = shuffledIndicies[iter];
            Field fieldToDraw = field[idx];
            AccumulatedLongings longings = fieldToDraw.longingsFromNeighbours();
//            int longingPower = longings.sumOfPower();

            ProbabilityQueue pq = null;

            // have a fixed chance (0.33 for normal longings) to only deal with longings, if existent
            if(rng.nextDouble() < longings.getMaxPriority()) {
                // only look at longings

                Map<String, Double> powerOfLetters = longings.powerOfLetters();

                Map<String, Double> powerOfLettersAdapted = new HashMap<>();
                double totalAdaptedPower = 0;
                for (Map.Entry<String, Double> entry : powerOfLetters.entrySet()) {
                    ProbabilityQueue queueOfLetter = charProbs.get(entry.getKey());
                    // if a letter hasn't been drawn at all, or has been drawn but still has a high prob
                    // don't adapt the power
                    // otherwise: divide it by four
                    double adaptedPower = 0;
                    if (queueOfLetter.timesChosen == 0 ||
                            (queueOfLetter.timesChosen == 1 && queueOfLetter.peekProb() > 10) ) adaptedPower = entry.getValue();
                    else adaptedPower = entry.getValue() / 10;

                    powerOfLettersAdapted.put(entry.getKey(), adaptedPower);
                    totalAdaptedPower += adaptedPower;
                }

                double remaining = rng.nextDouble()*totalAdaptedPower;

                for (Map.Entry<String, Double> entry : powerOfLettersAdapted.entrySet()) {
                    remaining -= entry.getValue();
                    if (remaining <= 0) {
                        pq = charProbs.get(entry.getKey());
                        break;
                    }
                }



            } else {
                // don't look at longings at all, just draw normally
                int remaining = rng.nextInt(total);

                for (int j = 0; j < charProbs.size(); j++) {
                    pq = charProbs.get(charProbsIndexToLetter.get(j));
                    remaining -= pq.peekProb();
//                remaining -= longings.powerOfLetter(pq.getLetter());
                    if (pq.peekProb() > 0 && remaining <= 0) {
                        break;
                    }
                }
            }




            String letter = pq.getLetter();
            Longing l = null;
            if (longingMap.containsKey(letter)) l = longingMap.get(letter);
            field[idx].setValue(pq.getLetter(), l);

            total -= pq.getProb(); // removes the prob
            total += pq.peekProb();

        }

        String[] board = new String[size];
        for (int i = 0; i < size; i++) {
            board[i] = field[i].getValue();
        }

        return board;
    }


    // TODO: think of a more intuitive name
    public static class BoardSeed {
        /* Idea: We can deterministically generate boards based on either a given set of letters
            or a numerical seed for the random generator. This class tries to manage both cases,
            If both letters and seed are null, it generates a random board.
        */
        public String[] letters;
        public Long seed;

        public BoardSeed(String[] letters) {
            this.letters = letters;
            this.seed = null;
        }

        public BoardSeed(Long seed) {
            this.seed = seed;
            this.letters = null;
        }

        public static BoardSeed fromPreviousBoard(Board prevBoard) {
            return new BoardSeed(prevBoard.getRotationInvariantHash());
        }
    }

    public static class ProbabilityQueue {

        private final String letter;
        private final LinkedList<Integer> probQueue;
        public int timesChosen = 0;

        ProbabilityQueue(String l) {
            letter = l;
            probQueue = new LinkedList<>();
        }

        /**
         * Already has any mandatory suffix applied (hopefully!).
         */
        public String getLetter() {
            return letter;
        }

        void addProb(int p) {
            probQueue.add(p);
        }

        int peekProb() {
            if (probQueue.isEmpty())
                return 0;
            return probQueue.peek();
        }

        int getProb() {
            timesChosen += 1;
            if (probQueue.isEmpty())
                return 0;
            return probQueue.remove();
        }

    }

}
