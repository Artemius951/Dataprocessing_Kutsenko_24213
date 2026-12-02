package ru.nsu.kutsenko.X1;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PeopleParserTest {
    @TempDir
    Path directory;

    private ParseResult parse(String xml) throws Exception {
        Path input = directory.resolve("input.xml");
        Files.writeString(input, "<people>" + xml + "</people>");
        return PeopleParser.parse(input.toString());
    }

    private Person person(ParseResult result, String id) {
        return result.getPeople().stream().filter(p -> id.equals(p.id))
            .findFirst().orElseThrow();
    }

    @Test
    void revisitsFragmentsAfterNewRelationshipsAreMerged() throws Exception {
        String identified = """
            <person id="A" name="Sam Lee"><gender>M</gender></person>
            <person id="B" name="Sam Lee"><gender>F</gender></person>
            <person id="S" name="Pat Ray"/>
            """;
        String spouseOnly = """
            <person name="Sam Lee"><spouce value="S"/><children-number value="1"/></person>
            """;
        String genderAndSpouse = """
            <person name="Sam Lee"><gender>M</gender><spouce value="S"/></person>
            """;
        for (String fragments : List.of(spouseOnly + genderAndSpouse, genderAndSpouse + spouseOnly)) {
            ParseResult result = parse(identified + fragments);
            assertTrue(result.getUnresolved().isEmpty());
            assertEquals("S", person(result, "A").spouseRef);
            assertEquals(java.util.Set.of(1), person(result, "A").childrenNumberClaims);
            assertTrue(person(result, "B").childrenNumberClaims.isEmpty());
        }
    }

    @Test
    void usesDeclaredCountsToDistinguishNamesakes() throws Exception {
        ParseResult result = parse("""
            <person id="A" name="Sam Lee"><siblings-number value="2"/></person>
            <person id="B" name="Sam Lee"><siblings-number value="3"/></person>
            <person name="Sam Lee"><siblings-number value="3"/><gender>M</gender></person>
            """);
        assertTrue(result.getUnresolved().isEmpty());
        assertNull(person(result, "A").gender);
        assertEquals("male", person(result, "B").gender);
    }

    @Test
    void incompleteChildListDoesNotProveAChildCount() throws Exception {
        ParseResult result = parse("""
            <person id="A" name="Sam Lee"/>
            <person id="B" name="Sam Lee"><children><child id="C"/></children></person>
            <person id="C" name="Chris Lee"/>
            <person name="Sam Lee"><children-number value="1"/></person>
            """);
        assertEquals(1, result.getUnresolved().size());
    }

    @Test
    void leavesNameOnlyFragmentsAmbiguous() throws Exception {
        ParseResult result = parse("""
            <person id="A" name="Sam Lee"/>
            <person id="B" name="Sam Lee"/>
            <person name="  Sam   Lee "/>
            """);
        assertEquals(2, result.getPeople().size());
        assertEquals(1, result.getUnresolved().size());
    }

    @Test
    void siblingEvidenceCannotMatchAParent() throws Exception {
        ParseResult result = parse("""
            <person id="A" name="Sam Lee"><parent value="P"/></person>
            <person id="B" name="Sam Lee"><siblings val="P"/></person>
            <person id="P" name="Pat Lee"/>
            <person name="Sam Lee"><siblings val="P"/><children-number value="0"/></person>
            """);
        assertTrue(result.getUnresolved().isEmpty());
        assertTrue(person(result, "A").childrenNumberClaims.isEmpty());
        assertEquals(java.util.Set.of(0), person(result, "B").childrenNumberClaims);
    }

    @Test
    void spouseCannotBeThePersonItself() throws Exception {
        ParseResult result = parse("""
            <person id="A" name="Sam Lee"/>
            <person id="B" name="Sam Lee"/>
            <person name="Sam Lee"><wife value="A"/></person>
            """);
        assertTrue(result.getUnresolved().isEmpty());
        assertEquals("A", person(result, "B").spouseRef);
        assertEquals("male", person(result, "B").gender);
    }

    @Test
    void resolvesParentAndChildWithTheSameName() throws Exception {
        ParseResult result = parse("""
            <person id="A" name="Sam Lee"><parent>Sam Lee</parent></person>
            <person id="B" name="Sam Lee"><children><child>Sam Lee</child></children></person>
            """);
        assertEquals(java.util.Set.of("B"), person(result, "A").parentRefs);
        assertEquals(java.util.Set.of("A"), person(result, "B").childRefs);
    }

    @Test
    void explicitNoSpouseDistinguishesNamesakes() throws Exception {
        for (String marker : List.of("<spouce/>", "<spouce value=\"NONE\"/>",
            "<spouce>NONE</spouce>", "<spouce value=\"\"/>")) {
            ParseResult result = parse("""
                <person id="A" name="Sam Lee"><spouce value="S"/></person>
                <person id="B" name="Sam Lee"/>
                <person id="S" name="Pat Ray"/>
                <person name="Sam Lee">%s<children-number value="0"/></person>
                """.formatted(marker));
            assertTrue(result.getUnresolved().isEmpty());
            assertTrue(person(result, "B").noSpouse);
            assertFalse(person(result, "A").noSpouse);
            assertEquals(java.util.Set.of(0), person(result, "B").childrenNumberClaims);
        }
    }

    @Test
    void unknownParentsMarkerDistinguishesNamesakes() throws Exception {
        for (String marker : List.of("<parent value=\"UNKNOWN\"/>", "<parent>UNKNOWN</parent>")) {
            ParseResult result = parse("""
                <person id="A" name="Sam Lee"><parent value="P"/></person>
                <person id="B" name="Sam Lee"/>
                <person id="P" name="Pat Lee"/>
                <person name="Sam Lee">%s<gender>F</gender></person>
                """.formatted(marker));
            assertTrue(result.getUnresolved().isEmpty());
            assertTrue(person(result, "B").parentsUnknown);
            assertEquals("female", person(result, "B").gender);
            assertNull(person(result, "A").gender);
        }
    }

    @Test
    void missingRelationsAndUnknownSpouseDoNotProveAbsence() throws Exception {
        for (String fragment : List.of("", "<spouce value=\"UNKNOWN\"/>")) {
            ParseResult result = parse("""
                <person id="A" name="Sam Lee"><spouce value="S"/><parent value="P"/></person>
                <person id="B" name="Sam Lee"><spouce value="NONE"/><parent value="UNKNOWN"/></person>
                <person id="S" name="Pat Ray"/>
                <person id="P" name="Pat Lee"/>
                <person name="Sam Lee">%s</person>
                """.formatted(fragment));
            assertEquals(1, result.getUnresolved().size());
            assertFalse(result.getUnresolved().get(0).noSpouse);
            assertFalse(result.getUnresolved().get(0).parentsUnknown);
        }
    }

    @Test
    void textualSpouseDoesNotCreateAnAbsenceMarker() throws Exception {
        ParseResult result = parse("""
            <person id="A" name="Sam Lee"><spouce>S</spouce></person>
            <person id="S" name="Pat Ray"/>
            """);
        assertEquals("S", person(result, "A").spouseRef);
        assertFalse(person(result, "A").noSpouse);
    }

    @Test
    void preservesAbsenceMarkersWhenReadingWrittenXml() throws Exception {
        ParseResult original = parse("""
            <person id="A" name="Sam Lee"><spouce/><parent value="UNKNOWN"/></person>
            """);
        Path output = directory.resolve("markers.xml");
        PeopleWriter.write(original.getPeople(), output.toString());
        ParseResult reread = PeopleParser.parse(output.toString());
        assertTrue(person(reread, "A").noSpouse);
        assertTrue(person(reread, "A").parentsUnknown);
        assertNull(person(reread, "A").spouseRef);
        assertTrue(person(reread, "A").parentRefs.isEmpty());
    }

    @Test
    void preservesRelationshipsWhenReadingWrittenXml() throws Exception {
        ParseResult original = parse("""
            <person id="A" name="Alex Lee"><siblings val="B"/><children><son id="C"/></children></person>
            <person id="B" name="Sam Lee"><gender>M</gender></person>
            <person id="C" name="Chris Lee"/>
            """);
        Path output = directory.resolve("output.xml");
        PeopleWriter.write(original.getPeople(), output.toString());
        ParseResult reread = PeopleParser.parse(output.toString());
        assertEquals(person(original, "A").childRefs, person(reread, "A").childRefs);
        assertEquals(person(original, "A").siblingRefs, person(reread, "A").siblingRefs);
        assertEquals("brother", person(reread, "A").siblingRefs.get("B"));
    }
}
