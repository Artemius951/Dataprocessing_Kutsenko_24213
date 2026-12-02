package ru.nsu.kutsenko.X1;

import java.util.*;

public class Person {
    public String id;
    public String firstName;
    public String lastName;
    public String gender;

    public String spouseRef;
    public boolean noSpouse;
    public boolean parentsUnknown;
    public Set<String> parentRefs = new LinkedHashSet<>();
    public Map<String, String> siblingRefs = new LinkedHashMap<>();
    public Set<String> childRefs = new LinkedHashSet<>();

    public Set<Integer> childrenNumberClaims = new LinkedHashSet<>();
    public Set<Integer> siblingsNumberClaims = new LinkedHashSet<>();

    public String fullName() {
        String first = firstName == null ? "" : firstName.trim();
        String last = lastName == null ? "" : lastName.trim();
        return (first + " " + last).trim();
    }

    public String nameKey() {
        return normalizeName(fullName());
    }

    public static String normalizeName(String value) {
        return value == null
            ? ""
            : value.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    @Override
    public String toString() {
        return (id == null ? "(без ID)" : id) + " " + fullName();
    }
}
