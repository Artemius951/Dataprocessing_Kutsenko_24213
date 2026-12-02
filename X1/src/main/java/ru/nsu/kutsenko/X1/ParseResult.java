package ru.nsu.kutsenko.X1;

import java.util.List;

public class ParseResult {
    private final List<Person> people;
    private final List<Person> unresolved;

    public ParseResult(List<Person> people, List<Person> unresolved) {
        this.people = List.copyOf(people);
        this.unresolved = List.copyOf(unresolved);
    }

    public List<Person> getPeople() {
        return people;
    }

    public List<Person> getUnresolved() {
        return unresolved;
    }
}