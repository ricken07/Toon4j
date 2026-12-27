package com.rickenbazolo.toon.core;

import com.rickenbazolo.toon.Toon;
import com.rickenbazolo.toon.config.ToonOptions;
import com.rickenbazolo.toon.config.ToonOptions.Delimiter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class HeaderFieldRoundTripTest {

    private static ToonOptions with(Delimiter delimiter) {
        return new ToonOptions(2, delimiter, false, true);
    }

    private static String roundTrip(Object value, Delimiter delimiter) {
        var options = with(delimiter);
        return Toon.decode(Toon.encode(value, options), options).toString();
    }

    private static final List<String> NAMES = List.of(
        "a,b", "Nom, prénom", "a}b", "a{b", "a|b", "first name", "a:b",
        "say \"hi\"", "back\\slash", " lead", "trail ", "tab\tname", "a\"b", "x y,z|w}");

    @Test
    void everyNameRoundTripsUnderKeyAndAtRoot() {
        for (var delimiter : Delimiter.values()) {
            for (var name : NAMES) {
                var row = Map.of(name, 1);
                var options = with(delimiter);
                var keyed = Toon.decode(Toon.encode(Map.of("t", List.of(row)), options), options);
                assertThat(keyed.get("t").get(0).propertyNames())
                    .as("%s under key, %s", name, delimiter).containsExactly(name);
                assertThat(keyed.get("t").get(0).get(name).asInt()).isEqualTo(1);
                var root = Toon.decode(Toon.encode(List.of(row), options), options);
                assertThat(root.get(0).propertyNames())
                    .as("%s at root, %s", name, delimiter).containsExactly(name);
                assertThat(root.get(0).get(name).asInt()).isEqualTo(1);
            }
        }
    }

    @Test
    void exactIssueExamples() {
        assertThat(roundTrip(Map.of("t", List.of(Map.of("a,b", 1))), Delimiter.COMMA))
            .isEqualTo("{\"t\":[{\"a,b\":1}]}");
        assertThat(roundTrip(List.of(Map.of("a,b", 1)), Delimiter.COMMA))
            .isEqualTo("[{\"a,b\":1}]");
        assertThat(roundTrip(List.of(Map.of("first name", 1)), Delimiter.TAB))
            .isEqualTo("[{\"first name\":1}]");
        assertThat(roundTrip(Map.of("t", List.of(Map.of("a|b", 1))), Delimiter.PIPE))
            .isEqualTo("{\"t\":[{\"a|b\":1}]}");
        assertThat(roundTrip(Map.of("t", List.of(Map.of("a}b", 1))), Delimiter.PIPE))
            .isEqualTo("{\"t\":[{\"a}b\":1}]}");
    }

    @ParameterizedTest
    @EnumSource(Delimiter.class)
    void severalColumnsWithOneQuoted(Delimiter delimiter) {
        var row = new LinkedHashMap<String, Object>();
        row.put("id", 1);
        row.put("Nom, prénom", "Ada");
        row.put("z}", true);
        var json = roundTrip(Map.of("t", List.of(row, row)), delimiter);
        assertThat(json).isEqualTo(
            "{\"t\":[{\"Nom, prénom\":\"Ada\",\"id\":1,\"z}\":true},{\"Nom, prénom\":\"Ada\",\"id\":1,\"z}\":true}]}");
    }

    @ParameterizedTest
    @EnumSource(Delimiter.class)
    void plainNamesStayUnquoted(Delimiter delimiter) {
        var toon = Toon.encode(List.of(Map.of("id", 1, "name", "x", "a.b_c", 2)), with(delimiter));
        assertThat(toon).contains("{a.b_c").doesNotContain("\"a.b_c\"").doesNotContain("\"id\"");
        var keyed = Toon.encode(Map.of("t", List.of(Map.of("id", 1))), with(delimiter));
        assertThat(keyed).contains("{id}:");
    }

    @Test
    void quotedHeaderShapes() {
        assertThat(Toon.encode(List.of(Map.of("a,b", 1)), with(Delimiter.COMMA)))
            .startsWith("[1]{\"a,b\"}:");
        assertThat(Toon.encode(List.of(Map.of("a|b", 1)), with(Delimiter.PIPE)))
            .contains("{\"a|b\"}:");
    }

    @Test
    void spaceNameStaysUnquotedWithCommaAndPipe() {
        assertThat(Toon.encode(List.of(Map.of("first name", 1)), with(Delimiter.COMMA)))
            .contains("{first name}:");
        assertThat(Toon.encode(List.of(Map.of("first name", 1)), with(Delimiter.PIPE)))
            .contains("{first name}:");
    }

    @Test
    void legacyUnquotedHeadersStillRead() {
        assertThat(Toon.decode("[1]{first name,a\"b}:\n1,2").toString())
            .isEqualTo("[{\"first name\":1,\"a\\\"b\":2}]");
        assertThat(Toon.decode("t[1|]{a b|c}:\n  1|2").toString())
            .isEqualTo("{\"t\":[{\"a b\":1,\"c\":2}]}");
    }
}
