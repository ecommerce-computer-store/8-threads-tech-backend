
package threads.tech.service.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JsonUtilTest {

    private JsonUtil jsonUtil;

    @BeforeEach
    void setUp() {
        jsonUtil = new JsonUtil(new ObjectMapper());
    }

    @Test
    void escapeDauNhayKepVaXuongDong() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("a", "x\"y\n");
        map.put("n", 5);
        map.put("z", null);

        assertEquals(
                "{\"a\":\"x\\\"y\\n\",\"n\":5,\"z\":null}",
                jsonUtil.toJson(map)
        );
    }

    @Test
    void mapRongLaObjectRong() {
        assertEquals(
                "{}",
                jsonUtil.toJson(new LinkedHashMap<>())
        );
    }
}
