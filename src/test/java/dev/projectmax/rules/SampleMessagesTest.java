package dev.projectmax.rules;

import dev.projectmax.core.Finding;
import dev.projectmax.core.Severity;
import dev.projectmax.core.ValidationReport;
import dev.projectmax.core.Validator;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Runs every sample in samples/pacs008 and checks that exactly the expected rules fire.
 * The expectations live in samples/pacs008/expected.csv, so adding a sample needs no code change.
 */
class SampleMessagesTest {

    private static final Path SAMPLES = Path.of("samples", "pacs008");
    private static final Validator VALIDATOR = Pacs008CbprRules.validator();

    static Stream<Arguments> samples() throws IOException {
        return Files.readAllLines(SAMPLES.resolve("expected.csv")).stream()
                .skip(1)
                .filter(line -> !line.isBlank())
                .map(line -> {
                    String[] parts = line.split(",", -1);
                    Set<String> expected = Arrays.stream(parts[1].split(";"))
                            .map(String::trim)
                            .filter(s -> !s.isEmpty())
                            .collect(Collectors.toCollection(TreeSet::new));
                    return Arguments.of(parts[0].trim(), expected);
                });
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("samples")
    void firesExactlyTheExpectedRules(String file, Set<String> expected) throws IOException {
        ValidationReport report = VALIDATOR.validate(Files.readAllBytes(SAMPLES.resolve(file)));

        Set<String> fired = report.findings().stream()
                .filter(f -> f.severity() != Severity.INFO)
                .map(Finding::ruleId)
                .collect(Collectors.toCollection(TreeSet::new));

        assertEquals(expected, fired, () -> "Findings for " + file + ":\n" + report.findings());
    }
}
