package threads.tech.service.payment;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JsonUtilTest {

    @Test
    void escapeDauNhayKepVaXuongDong() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("a", "x\"y\n");
        map.put("n", 5);
        map.put("z", null);

        assertEquals(
                "{\"a\":\"x\\\"y\\n\",\"n\":5,\"z\":null}",
                JsonUtil.toJson(map)
        );
    }

    @Test
    void mapRongLaObjectRong() {
        assertEquals("{}", JsonUtil.toJson(new LinkedHashMap<>()));
    }
}