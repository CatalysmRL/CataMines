package me.catalysmrl.catamines.model.yaml;

import java.util.List;

/** A mine file that can't be loaded. Lists every problem found, each prefixed with its path in the file. */
public class MineFormatException extends Exception {

    private final String source;
    private final List<String> problems;

    public MineFormatException(String source, List<String> problems) {
        super(source + ": " + problems.size() + (problems.size() == 1 ? " problem" : " problems")
                + "\n - " + String.join("\n - ", problems));
        this.source = source;
        this.problems = List.copyOf(problems);
    }

    /** The file (or other source) that failed to load. */
    public String getSource() {
        return source;
    }

    /** Problems like {@code variants.jackpot.steps[1].fill: unknown region 'centre'}. */
    public List<String> getProblems() {
        return problems;
    }
}
