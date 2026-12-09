import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.InputStream;

public class Test {

    public static void load() {

        try {

            ObjectMapper mapper = new ObjectMapper();

            InputStream is =
                    Test.class.getResourceAsStream(
                            "/countries.geojson"
                    );

            System.out.println("InputStream = " + is);

            if (is == null) {
                System.out.println(
                        "countries.geojson wurde NICHT gefunden!"
                );
                return;
            }

            JsonNode root = mapper.readTree(is);

            JsonNode features =
                    root.get("features");

            System.out.println(
                    "Länder: " + features.size()
            );

        }
        catch (Exception e) {
            e.printStackTrace();
        }
    }
}