package io.ltr8.vectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The reader's faults of a case, judged by planted files: what it must find before any port is asked the case. */
class HubSuiteCaseFaultsTest {

    private static final Map<String, HubSuite.Format> FORMATS = Map.of("duration",
            new HubSuite.Format(Set.of(), Map.of("DIGIT", true), Set.of()));

    private static List<String> faults(Path dir, String refused) throws IOException {
        Path file = dir.resolve("fam.json");
        Files.writeString(file, "{\"family\": \"fam\", \"about\": \"A test.\", \"cases\": [\n"
                + "{\"id\": \"fam.1\", \"format\": \"duration\", \"input\": \"P1D\", \"refused\": " + refused + "}\n"
                + "]}\n", StandardCharsets.US_ASCII);
        return HubSuite.read(file, FORMATS, c -> List.of(), new HashMap<>()).faults();
    }

    /** An index counts the text's code points and its end is its length: an index past it is the case's fault. */
    @Test
    void anIndexPastTheEndOfItsTextIsAFaultOfTheCase(@TempDir Path dir) throws IOException {
        assertEquals(List.of(), faults(dir, "{\"reason\": \"DIGIT\", \"index\": 3}"));
        List<String> past = faults(dir, "{\"reason\": \"DIGIT\", \"index\": 4}");
        assertTrue(past.size() == 1 && past.get(0).contains("past the end of its text"), past.toString());
    }
}
