package ru.nsu.kutsenko.X1;

import java.util.List;
import java.nio.file.Path;

public class Main {
    public static void main(String[] args) throws Exception {
        String input = args.length > 0 ? args[0] : "people.xml";
        String output = args.length > 1 ? args[1] : "people_clean.xml";

        ParseResult result = PeopleParser.parse(input);
        List<Person> people = result.getPeople();
        List<Person> unresolved = result.getUnresolved();

        PeopleParser.resolveReferences(people);
        PeopleParser.validate(people);

        System.out.println("Parsed: " + people.size() + " persons");
        System.out.println("Unresolved: " + unresolved.size() + " fragments");

        PeopleWriter.write(people, output);
        Path outputPath = Path.of(output);
        String outputName = outputPath.getFileName().toString().replaceFirst("\\.xml$", "");
        Path unresolvedPath = outputPath.resolveSibling(outputName + "_unresolved.xml");
        PeopleWriter.writeUnresolved(unresolved, unresolvedPath.toString());
        System.out.println("Written to " + output);
        System.out.println("Unresolved fragments written to " + unresolvedPath);
    }
}
