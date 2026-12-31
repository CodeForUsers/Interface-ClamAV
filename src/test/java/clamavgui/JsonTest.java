package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JsonTest {
    @Test
    void roundTripKeepsNestedValues() throws Exception {
        Map<String, Object> source = Map.of(
                "method", "startScan",
                "params", Map.of(
                        "target", "/tmp/a\"b",
                        "busy", false,
                        "paths", List.of("/tmp/one", "/tmp/two")));
        Object parsed = Json.parse(Json.stringify(source));
        Map<String, Object> object = Json.object(parsed);
        assertEquals("startScan", Json.string(object, "method"));
        Map<String, Object> params = Json.object(object.get("params"));
        assertEquals("/tmp/a\"b", Json.string(params, "target"));
        assertEquals(List.of("/tmp/one", "/tmp/two"), Json.strings(params, "paths"));
        Messages.install(AppLanguage.ES);
        assertTrue(Json.stringify(Messages.catalog()).contains("scan.start"));
    }
}
