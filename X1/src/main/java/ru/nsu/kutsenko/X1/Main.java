package ru.nsu.kutsenko.X1;

import java.util.List;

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
        PeopleWriter.writeUnresolved(unresolved, "people_clean_unresolved.xml");
        System.out.println("Written to " + output);
    }
}