package ru.nsu.kutsenko.X1;

import javax.xml.stream.*;
import java.io.*;
import java.util.*;

public class PeopleParser {

    public static ParseResult parse(String path)
        throws IOException, XMLStreamException {
        XMLInputFactory factory = XMLInputFactory.newInstance();

        List<Person> raw = new ArrayList<>();
        Person current = null;
        String textTag = null;
        boolean textHasValueAttribute = false;
        StringBuilder text = new StringBuilder();

        try (InputStream input = new FileInputStream(path)) {
            XMLStreamReader reader = factory.createXMLStreamReader(input);

            try {
                while (reader.hasNext()) {
                    int event = reader.next();

                    if (event == XMLStreamConstants.START_ELEMENT) {
                        String name = reader.getLocalName();

                        if ("person".equals(name)) {
                            current = new Person();

                            String id = reader.getAttributeValue(null, "id");
                            if (id != null && !id.isBlank()) {
                                current.id = id.trim();
                            }

                            String fullName = reader.getAttributeValue(null, "name");
                            if (fullName != null) {
                                applyFullName(current, fullName);
                            }

                            raw.add(current);
                            continue;
                        }

                        if (current == null) {
                            continue;
                        }

                        readAttributes(reader, current, name);

                        if (isTextElement(name)) {
                            textTag = name;
                            textHasValueAttribute = reader.getAttributeValue(null, "value") != null
                                || reader.getAttributeValue(null, "id") != null
                                || reader.getAttributeValue(null, "status") != null;
                            text.setLength(0);
                        }
                    } else if (event == XMLStreamConstants.CHARACTERS
                        || event == XMLStreamConstants.CDATA) {
                        if (textTag != null) {
                            text.append(reader.getText());
                        }
                    } else if (event == XMLStreamConstants.END_ELEMENT) {
                        String name = reader.getLocalName();

                        if (current != null && name.equals(textTag)) {
                            if (!textHasValueAttribute || !text.toString().isBlank()) {
                                readText(current, textTag, text.toString());
                            }
                            textTag = null;
                            text.setLength(0);
                        }

                        if ("person".equals(name)) {
                            current = null;
                            textTag = null;
                            text.setLength(0);
                        }
                    }
                }
            } finally {
                reader.close();
            }
        }

        return merge(raw);
    }

    private static boolean isTextElement(String name) {
        return switch (name) {
            case "first", "family", "firstname", "surname", "family-name",
                 "fullname", "gender", "parent", "father", "mother",
                 "spouse", "spouce", "wife", "husband",
                 "brother", "sister", "sibling",
                 "son", "daughter", "child" -> true;
            default -> false;
        };
    }

    private static void readAttributes(
        XMLStreamReader reader,
        Person person,
        String element
    ) throws XMLStreamException {
        String value = reader.getAttributeValue(null, "value");
        String id = reader.getAttributeValue(null, "id");

        switch (element) {
            case "id" -> {
                if (person.id == null && value != null && !value.isBlank()) {
                    person.id = value.trim();
                }
            }
            case "first", "firstname" -> {
                if (value != null) person.firstName = clean(value);
            }
            case "family", "surname", "family-name" -> {
                if (value != null) person.lastName = clean(value);
            }
            case "fullname" -> {
                if (value != null) applyFullName(person, value);
            }
            case "gender" -> {
                if (value != null) person.gender = normalizeGender(value);
            }
            case "parent", "father", "mother" -> {
                if (value != null) addParent(person, value);
                else if (id != null) addParent(person, id);
            }
            case "parents" -> {
                if ("unknown".equals(reader.getAttributeValue(null, "status"))) {
                    person.parentsUnknown = true;
                }
            }
            case "spouse", "spouce", "wife", "husband" -> {
                if ("none".equals(reader.getAttributeValue(null, "status"))) {
                    person.noSpouse = true;
                }
                if (value != null) addSpouse(person, value);
                else if (id != null) addSpouse(person, id);
                inferSpouseGender(person, element);
            }
            case "siblings" -> {
                String refs = reader.getAttributeValue(null, "val");
                if (refs != null) {
                    for (String ref : refs.trim().split("\\s+")) {
                        addSibling(person, ref, "sibling");
                    }
                }
            }
            case "brother", "sister", "sibling" -> {
                if (value != null) addSibling(person, value, element);
                else if (id != null) addSibling(person, id, element);
            }
            case "son", "daughter", "child" -> {
                if (value != null) addChild(person, value);
                else if (id != null) addChild(person, id);
            }
            case "children-number" -> {
                if (value != null) {
                    person.childrenNumberClaims.add(
                        parseCount(reader, value, element)
                    );
                }
            }
            case "siblings-number" -> {
                if (value != null) {
                    person.siblingsNumberClaims.add(
                        parseCount(reader, value, element)
                    );
                }
            }
        }
    }

    private static int parseCount(
        XMLStreamReader reader,
        String value,
        String tag
    ) throws XMLStreamException {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            throw new XMLStreamException(
                "Invalid number in <" + tag + ">: " + value,
                reader.getLocation(),
                e
            );
        }
    }

    private static void readText(Person person, String tag, String rawText) {
        String value = clean(rawText);
        if (value.isEmpty()) {
            if (Set.of("spouse", "spouce", "wife", "husband").contains(tag)) {
                addSpouse(person, value);
            }
            return;
        }

        switch (tag) {
            case "first", "firstname" -> {
                if (person.firstName == null || person.firstName.isBlank()) {
                    person.firstName = value;
                }
            }
            case "family", "surname", "family-name" -> {
                if (person.lastName == null || person.lastName.isBlank()) {
                    person.lastName = value;
                }
            }
            case "fullname" -> applyFullName(person, value);
            case "gender" -> {
                if (person.gender == null) {
                    person.gender = normalizeGender(value);
                }
            }
            case "parent", "father", "mother" -> addParent(person, value);
            case "spouse", "spouce", "wife", "husband" -> {
                addSpouse(person, value);
                inferSpouseGender(person, tag);
            }
            case "brother" -> addSibling(person, value, "brother");
            case "sister" -> addSibling(person, value, "sister");
            case "sibling" -> addSibling(person, value, "sibling");
            case "son", "daughter", "child" -> addChild(person, value);
        }
    }

    private static void addParent(Person person, String value) {
        String ref = clean(value);
        if ("UNKNOWN".equalsIgnoreCase(ref)) person.parentsUnknown = true;
        if (!isUnknown(ref)) person.parentRefs.add(ref);
    }

    private static void addSpouse(Person person, String value) {
        String ref = clean(value);
        if (ref.isEmpty() || "NONE".equalsIgnoreCase(ref)) person.noSpouse = true;
        if (!isUnknown(ref) && person.spouseRef == null) {
            person.spouseRef = ref;
        }
    }

    private static void inferSpouseGender(Person person, String tag) {
        if (person.gender == null && person.spouseRef != null) {
            if ("wife".equals(tag)) person.gender = "male";
            else if ("husband".equals(tag)) person.gender = "female";
        }
    }

    private static void addSibling(Person person, String value, String kind) {
        addSibling(person.siblingRefs, value, kind);
    }

    private static void addSibling(
        Map<String, String> siblings,
        String value,
        String kind
    ) {
        String ref = clean(value);
        if (isUnknown(ref)) return;

        String oldKind = siblings.get(ref);
        if (oldKind == null || "sibling".equals(oldKind)) {
            siblings.put(ref, kind);
        }
    }

    private static void addChild(Person person, String value) {
        String ref = clean(value);
        if (!isUnknown(ref)) person.childRefs.add(ref);
    }

    private static boolean isUnknown(String value) {
        return value.isBlank()
            || value.equalsIgnoreCase("UNKNOWN")
            || value.equalsIgnoreCase("NONE");
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", " ");
    }

    private static String normalizeGender(String value) {
        return switch (clean(value).toLowerCase(Locale.ROOT)) {
            case "f", "female" -> "female";
            case "m", "male" -> "male";
            default -> clean(value);
        };
    }

    private static void applyFullName(Person person, String fullName) {
        String normalized = clean(fullName);
        if (normalized.isEmpty()) return;

        String[] parts = normalized.split("\\s+");
        if (parts.length == 1) {
            if (person.firstName == null) person.firstName = parts[0];
        } else {
            if (person.firstName == null) person.firstName = parts[0];
            if (person.lastName == null) {
                person.lastName = parts[parts.length - 1];
            }
        }
    }

    private static ParseResult merge(List<Person> raw) {
        Map<String, Person> byId = new LinkedHashMap<>();
        List<Person> withoutId = new ArrayList<>();

        for (Person fragment : raw) {
            if (fragment.id == null || fragment.id.isBlank()) {
                withoutId.add(fragment);
                continue;
            }

            Person existing = byId.get(fragment.id);
            if (existing == null) {
                byId.put(fragment.id, fragment);
            } else {
                mergeInto(existing, fragment);
            }
        }

        List<Person> identifiedPeople = new ArrayList<>(byId.values());
        normalizeRelationships(identifiedPeople);

        // A newly attached fragment can identify another fragment on the next
        // pass. Apply each batch together so XML order does not affect matching.
        List<Person> pending = withoutId;
        while (!pending.isEmpty()) {
            Map<String, List<Person>> idsByName = buildNameIndex(identifiedPeople);
            List<Assignment> assignments = new ArrayList<>();
            List<Person> unresolved = new ArrayList<>();
            for (Person fragment : pending) {
                List<Person> candidates = idsByName.getOrDefault(
                    fragment.nameKey(), List.of());
                Person match = candidates.size() == 1 ? candidates.get(0)
                    : matchByEvidence(fragment, candidates, byId, idsByName);
                if (match == null) unresolved.add(fragment);
                else assignments.add(new Assignment(fragment, match));
            }
            pending = unresolved;
            if (assignments.isEmpty()) break;
            for (Assignment assignment : assignments) {
                mergeInto(assignment.person(), assignment.fragment());
            }
            normalizeRelationships(identifiedPeople);
        }

        for (Person fragment : pending) {
            System.err.printf("Unresolved '%s': insufficient evidence to choose an ID%n",
                fragment.fullName());
        }
        return new ParseResult(identifiedPeople, pending);
    }

    private static Person matchByEvidence(
        Person fragment, List<Person> candidates, Map<String, Person> byId,
        Map<String, List<Person>> byName
    ) {
        List<Person> compatible = new ArrayList<>();
        for (Person candidate : candidates) {
            if (isCompatible(fragment, candidate, byId, byName)) {
                compatible.add(candidate);
            }
        }
        if (compatible.size() == 1) return compatible.get(0);

        Person best = null;
        int bestScore = 0;
        boolean tied = false;
        for (Person candidate : compatible) {
            int score = relationshipScore(fragment, candidate, byId, byName);
            if (score > bestScore) {
                best = candidate;
                bestScore = score;
                tied = false;
            } else if (score > 0 && score == bestScore) {
                tied = true;
            }
        }
        return bestScore >= 8 && !tied ? best : null;
    }

    private static boolean isCompatible(
        Person fragment, Person candidate, Map<String, Person> byId,
        Map<String, List<Person>> byName
    ) {
        if (fragment.gender != null && candidate.gender != null
            && !fragment.gender.equals(candidate.gender)) return false;

        if (fragment.noSpouse && candidate.spouseRef != null
            || candidate.noSpouse && fragment.spouseRef != null) return false;
        // In this dataset UNKNOWN denotes no recorded parents. Keep this
        // explicit marker separate from a fragment that simply omits parents.
        if (fragment.parentsUnknown && !candidate.parentRefs.isEmpty()
            || candidate.parentsUnknown && !fragment.parentRefs.isEmpty()) return false;

        String spouse = referenceId(fragment.spouseRef, byId, byName);
        String candidateSpouse = referenceId(candidate.spouseRef, byId, byName);
        if (spouse != null && (spouse.equals(candidate.id)
            || candidateSpouse != null && !spouse.equals(candidateSpouse))) return false;

        if (!countsCompatible(fragment.childrenNumberClaims, candidate.childrenNumberClaims,
            candidate.childRefs.size())
            || !countsCompatible(fragment.siblingsNumberClaims, candidate.siblingsNumberClaims,
            candidate.siblingRefs.size())) return false;

        for (String ref : fragment.parentRefs) {
            String id = referenceId(ref, byId, byName);
            if (candidate.id.equals(id)
                || containsResolved(candidate.childRefs, id, byId, byName)
                || containsResolved(candidate.siblingRefs.keySet(), id, byId, byName)) return false;
        }
        for (String ref : fragment.childRefs) {
            String id = referenceId(ref, byId, byName);
            if (candidate.id.equals(id)
                || containsResolved(candidate.parentRefs, id, byId, byName)) return false;
        }
        for (String ref : fragment.siblingRefs.keySet()) {
            String id = referenceId(ref, byId, byName);
            if (candidate.id.equals(id)
                || containsResolved(candidate.parentRefs, id, byId, byName)
                || containsResolved(candidate.childRefs, id, byId, byName)) return false;
        }
        return true;
    }

    private static boolean countsCompatible(Set<Integer> claims, Set<Integer> known, int found) {
        // A partial list is only a lower bound. An empty list does not prove zero.
        for (int count : claims) {
            if (found > count || !known.isEmpty() && !known.contains(count)) return false;
        }
        return true;
    }

    private static Map<String, List<Person>> buildNameIndex(
        Collection<Person> people
    ) {
        Map<String, List<Person>> byName = new HashMap<>();

        for (Person person : people) {
            String key = person.nameKey();
            if (!key.isEmpty()) {
                byName.computeIfAbsent(key, ignored -> new ArrayList<>())
                    .add(person);
            }
        }

        return byName;
    }

    private static int relationshipScore(
        Person fragment,
        Person candidate,
        Map<String, Person> byId,
        Map<String, List<Person>> idsByName
    ) {
        int score = 0;

        if (fragment.spouseRef != null) {
            String spouseId = referenceId(fragment.spouseRef, byId, idsByName);

            if (spouseId != null) {
                if (spouseId.equals(
                    referenceId(candidate.spouseRef, byId, idsByName))) {
                    score += 8;
                }

                Person spouse = byId.get(spouseId);
                if (spouse != null
                    && candidate.id.equals(referenceId(
                    spouse.spouseRef, byId, idsByName))) {
                    score += 12;
                }
                for (Person possibleChild : byId.values()) {
                    if (containsResolved(
                        possibleChild.parentRefs,
                        candidate.id,
                        byId,
                        idsByName)
                        && containsResolved(
                        possibleChild.parentRefs,
                        spouseId,
                        byId,
                        idsByName)) {
                        score += 12;
                        break;
                    }
                }
            }
        }

        for (String parentRef : fragment.parentRefs) {
            String parentId = referenceId(parentRef, byId, idsByName);
            if (parentId == null) continue;

            if (containsResolved(
                candidate.parentRefs, parentId, byId, idsByName)) {
                score += 5;
            }

            Person parent = byId.get(parentId);
            if (parent != null
                && containsResolved(
                parent.childRefs, candidate.id, byId, idsByName)) {
                score += 10;
            }
        }

        for (String childRef : fragment.childRefs) {
            String childId = referenceId(childRef, byId, idsByName);
            if (childId == null) continue;

            if (containsResolved(
                candidate.childRefs, childId, byId, idsByName)) {
                score += 6;
            }

            Person child = byId.get(childId);
            if (child != null
                && containsResolved(
                child.parentRefs, candidate.id, byId, idsByName)) {
                score += 12;
            }
        }

        for (String siblingRef : fragment.siblingRefs.keySet()) {
            String siblingId = referenceId(siblingRef, byId, idsByName);
            if (siblingId == null) continue;

            boolean candidateListsSibling =
                candidate.siblingRefs.keySet().stream()
                    .map(ref -> referenceId(ref, byId, idsByName))
                    .anyMatch(siblingId::equals);

            if (candidateListsSibling) score += 6;

            Person sibling = byId.get(siblingId);
            if (sibling != null
                && sibling.siblingRefs.keySet().stream()
                .map(ref -> referenceId(ref, byId, idsByName))
                .anyMatch(candidate.id::equals)) {
                score += 12;
            }
        }

        return score;
    }

    private static boolean containsResolved(
        Collection<String> refs,
        String expectedId,
        Map<String, Person> byId,
        Map<String, List<Person>> idsByName
    ) {
        if (expectedId == null) return false;
        for (String ref : refs) {
            if (expectedId.equals(referenceId(ref, byId, idsByName))) {
                return true;
            }
        }
        return false;
    }

    private static String referenceId(
        String ref,
        Map<String, Person> byId,
        Map<String, List<Person>> idsByName
    ) {
        if (ref == null || ref.isBlank()) return null;
        if (byId.containsKey(ref)) return ref;

        List<Person> matches = idsByName.getOrDefault(
            Person.normalizeName(ref), List.of());

        return matches.size() == 1 ? matches.get(0).id : null;
    }

    private static void mergeInto(Person target, Person source) {
        target.noSpouse |= source.noSpouse;
        target.parentsUnknown |= source.parentsUnknown;
        if (target.firstName == null) {
            target.firstName = source.firstName;
        } else if (source.firstName != null
            && !target.firstName.equalsIgnoreCase(source.firstName)) {
            System.err.printf(
                "Conflicting first names for %s: %s / %s%n",
                target.id, target.firstName, source.firstName
            );
        }

        if (target.lastName == null) {
            target.lastName = source.lastName;
        } else if (source.lastName != null
            && !target.lastName.equalsIgnoreCase(source.lastName)) {
            System.err.printf(
                "Conflicting last names for %s: %s / %s%n",
                target.id, target.lastName, source.lastName
            );
        }

        if (target.gender == null) {
            target.gender = source.gender;
        } else if (source.gender != null
            && !target.gender.equalsIgnoreCase(source.gender)) {
            System.err.printf(
                "Conflicting genders for %s: %s / %s%n",
                target.id, target.gender, source.gender
            );
        }

        if (target.spouseRef == null) {
            target.spouseRef = source.spouseRef;
        }

        target.parentRefs.addAll(source.parentRefs);
        target.childRefs.addAll(source.childRefs);

        for (Map.Entry<String, String> entry : source.siblingRefs.entrySet()) {
            addSibling(target, entry.getKey(), entry.getValue());
        }

        target.childrenNumberClaims.addAll(source.childrenNumberClaims);
        target.siblingsNumberClaims.addAll(source.siblingsNumberClaims);
    }

    public static void resolveReferences(List<Person> people) {
        int[] counts = normalizeRelationships(people);
        System.out.println("References resolved: " + counts[0]);
        System.out.println("References unresolved: " + counts[1]);
    }

    private static int[] normalizeRelationships(List<Person> people) {
        Map<String, Person> byId = new HashMap<>();
        Map<String, List<Person>> byName = buildNameIndex(people);

        for (Person person : people) {
            if (person.id != null) {
                byId.put(person.id, person);
            }
        }

        Map<Person, Relations> snapshot = new IdentityHashMap<>();
        for (Person person : people) {
            snapshot.put(person, new Relations(
                person.spouseRef,
                new LinkedHashSet<>(person.parentRefs),
                new LinkedHashMap<>(person.siblingRefs),
                new LinkedHashSet<>(person.childRefs)
            ));
        }

        Map<Person, Relations> normalized = new IdentityHashMap<>();

        for (Person person : people) {
            Relations old = snapshot.get(person);

            String spouse = resolveInContext(
                old.spouse(), person, RelationType.SPOUSE,
                snapshot, byId, byName
            );

            Set<String> parents = new LinkedHashSet<>();
            for (String ref : old.parents()) {
                parents.add(resolveInContext(
                    ref, person, RelationType.PARENT,
                    snapshot, byId, byName
                ));
            }

            Map<String, String> siblings = new LinkedHashMap<>();
            for (Map.Entry<String, String> entry : old.siblings().entrySet()) {
                String ref = resolveInContext(
                    entry.getKey(), person, RelationType.SIBLING,
                    snapshot, byId, byName
                );
                Person sibling = byId.get(ref);
                String kind = entry.getValue();
                if ("sibling".equals(kind) && sibling != null) {
                    kind = siblingKindFor(sibling.gender);
                }
                addSibling(siblings, ref, kind);
            }

            Set<String> children = new LinkedHashSet<>();
            for (String ref : old.children()) {
                children.add(resolveInContext(
                    ref, person, RelationType.CHILD,
                    snapshot, byId, byName
                ));
            }

            normalized.put(person, new Relations(
                spouse, parents, siblings, children
            ));
        }

        for (Person person : people) {
            Relations relations = normalized.get(person);
            person.spouseRef = relations.spouse();
            person.parentRefs = relations.parents();
            person.siblingRefs = relations.siblings();
            person.childRefs = relations.children();
        }

        addReciprocalRelationships(people, byId);

        int resolved = 0;
        int unresolved = 0;

        for (Person person : people) {
            if (person.spouseRef != null) {
                if (byId.containsKey(person.spouseRef)) resolved++;
                else unresolved++;
            }

            for (String ref : person.parentRefs) {
                if (byId.containsKey(ref)) resolved++;
                else unresolved++;
            }

            for (String ref : person.siblingRefs.keySet()) {
                if (byId.containsKey(ref)) resolved++;
                else unresolved++;
            }

            for (String ref : person.childRefs) {
                if (byId.containsKey(ref)) resolved++;
                else unresolved++;
            }
        }

        return new int[]{resolved, unresolved};
    }

    private static String resolveInContext(
        String ref,
        Person source,
        RelationType relationType,
        Map<Person, Relations> snapshot,
        Map<String, Person> byId,
        Map<String, List<Person>> byName
    ) {
        if (ref == null || ref.isBlank() || byId.containsKey(ref)) {
            return ref;
        }

        List<Person> candidates = byName.getOrDefault(
                Person.normalizeName(ref), List.of()).stream()
            .filter(candidate -> !Objects.equals(candidate.id, source.id))
            .toList();

        if (candidates.size() == 1) {
            return candidates.get(0).id;
        }

        if (candidates.isEmpty() || source.id == null) {
            return ref;
        }

        List<Person> supported = new ArrayList<>();
        for (Person candidate : candidates) {
            if (candidate.id != null
                && !candidate.id.equals(source.id)
                && supportsRelation(
                source, candidate, relationType,
                snapshot, byId, byName)) {
                supported.add(candidate);
            }
        }

        return supported.size() == 1 ? supported.get(0).id : ref;
    }

    private static boolean supportsRelation(
        Person source,
        Person candidate,
        RelationType relationType,
        Map<Person, Relations> snapshot,
        Map<String, Person> byId,
        Map<String, List<Person>> byName
    ) {
        Relations sourceRelations = snapshot.get(source);
        Relations candidateRelations = snapshot.get(candidate);

        if (sourceRelations == null || candidateRelations == null) {
            return false;
        }

        return switch (relationType) {
            case SPOUSE -> candidateRelations.spouse() != null
                && source.id.equals(referenceId(
                candidateRelations.spouse(), byId, byName));

            case PARENT -> containsResolved(
                candidateRelations.children(),
                source.id,
                byId,
                byName
            );

            case CHILD -> containsResolved(
                candidateRelations.parents(),
                source.id,
                byId,
                byName
            );

            case SIBLING -> {
                boolean reciprocal = candidateRelations.siblings().keySet()
                    .stream()
                    .map(ref -> referenceId(ref, byId, byName))
                    .anyMatch(source.id::equals);

                yield reciprocal || shareParent(
                    sourceRelations, candidateRelations, byId, byName);
            }
        };
    }

    private static boolean shareParent(
        Relations first,
        Relations second,
        Map<String, Person> byId,
        Map<String, List<Person>> byName
    ) {
        for (String firstParent : first.parents()) {
            String firstId = referenceId(firstParent, byId, byName);
            if (firstId == null) continue;

            for (String secondParent : second.parents()) {
                if (firstId.equals(referenceId(secondParent, byId, byName))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void addReciprocalRelationships(
        List<Person> people,
        Map<String, Person> byId
    ) {
        List<ParentChildEdge> parentChildEdges = new ArrayList<>();
        List<SiblingEdge> siblingEdges = new ArrayList<>();
        List<SpouseEdge> spouseEdges = new ArrayList<>();

        for (Person person : people) {
            if (person.id == null) continue;

            for (String parentId : person.parentRefs) {
                if (byId.containsKey(parentId)) {
                    parentChildEdges.add(
                        new ParentChildEdge(parentId, person.id));
                }
            }

            for (String childId : person.childRefs) {
                if (byId.containsKey(childId)) {
                    parentChildEdges.add(
                        new ParentChildEdge(person.id, childId));
                }
            }

            for (String siblingId : person.siblingRefs.keySet()) {
                Person sibling = byId.get(siblingId);
                if (sibling != null && !isParentChild(person, sibling)) {
                    siblingEdges.add(new SiblingEdge(
                        sibling.id,
                        person.id,
                        siblingKindFor(person.gender)
                    ));
                }
            }

            if (person.spouseRef != null) {
                Person spouse = byId.get(person.spouseRef);
                if (spouse != null
                    && !person.id.equals(spouse.id)
                    && spouse.spouseRef == null) {
                    spouseEdges.add(new SpouseEdge(spouse.id, person.id));
                }
            }
        }

        for (ParentChildEdge edge : parentChildEdges) {
            Person parent = byId.get(edge.parentId());
            Person child = byId.get(edge.childId());
            parent.childRefs.add(child.id);
            child.parentRefs.add(parent.id);
        }

        for (SiblingEdge edge : siblingEdges) {
            Person person = byId.get(edge.personId());
            addSibling(person, edge.siblingId(), edge.kind());
        }

        for (SpouseEdge edge : spouseEdges) {
            Person spouse = byId.get(edge.personId());
            if (spouse.spouseRef == null) {
                spouse.spouseRef = edge.spouseId();
            }
        }
    }

    private static boolean isParentChild(Person first, Person second) {
        return first.parentRefs.contains(second.id)
            || second.parentRefs.contains(first.id)
            || first.childRefs.contains(second.id)
            || second.childRefs.contains(first.id);
    }

    private static String siblingKindFor(String gender) {
        if ("male".equalsIgnoreCase(gender)) return "brother";
        if ("female".equalsIgnoreCase(gender)) return "sister";
        return "sibling";
    }

    public static void validate(List<Person> people) {
        for (Person person : people) {
            String label = person.id != null ? person.id : person.fullName();
            if (label.isBlank()) label = "(без ID и имени)";

            if (person.noSpouse && person.spouseRef != null) {
                System.err.printf("Conflicting spouse absence for %s%n", label);
            }
            if (person.parentsUnknown && !person.parentRefs.isEmpty()) {
                System.err.printf("Conflicting unknown parents for %s%n", label);
            }

            int actualChildren = person.childRefs.size();
            int actualSiblings = person.siblingRefs.size();

            for (int declared : person.childrenNumberClaims) {
                if (declared != actualChildren) {
                    System.err.printf(
                        "Children count mismatch for %s: declared=%d, found=%d%n",
                        label, declared, actualChildren
                    );
                }
            }

            for (int declared : person.siblingsNumberClaims) {
                if (declared != actualSiblings) {
                    System.err.printf(
                        "Siblings count mismatch for %s: declared=%d, found=%d%n",
                        label, declared, actualSiblings
                    );
                }
            }
        }
    }

    private enum RelationType {
        SPOUSE, PARENT, CHILD, SIBLING
    }

    private record Relations(
        String spouse,
        Set<String> parents,
        Map<String, String> siblings,
        Set<String> children
    ) {}

    private record Assignment(Person fragment, Person person) {}
    private record ParentChildEdge(String parentId, String childId) {}
    private record SiblingEdge(String personId, String siblingId, String kind) {}
    private record SpouseEdge(String personId, String spouseId) {}
}