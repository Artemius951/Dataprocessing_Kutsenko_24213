package ru.nsu.kutsenko.X1;

import javax.xml.stream.*;
import java.io.*;
import java.util.*;

public class PeopleWriter {

    public static void write(List<Person> people, String path) throws Exception {
        writeDocument(people, path, "people");
    }

    public static void writeUnresolved(List<Person> people, String path) throws Exception {
        writeDocument(people, path, "unresolved-fragments");
    }

    private static void writeDocument(List<Person> people, String path, String root)
        throws Exception {
        XMLOutputFactory factory = XMLOutputFactory.newInstance();

        try (OutputStream output = new FileOutputStream(path)) {
            XMLStreamWriter writer = factory.createXMLStreamWriter(output, "UTF-8");
            try {
                writer.writeStartDocument("UTF-8", "1.0");
                writer.writeCharacters("\n");
                writer.writeStartElement(root);
                writer.writeAttribute("count", String.valueOf(people.size()));
                writer.writeCharacters("\n");

                for (Person person : people) writePerson(writer, person);

                writer.writeEndElement();
                writer.writeCharacters("\n");
                writer.writeEndDocument();
            } finally {
                writer.close();
            }
        }
    }

    private static void writePerson(XMLStreamWriter writer, Person person)
        throws XMLStreamException {
        writer.writeCharacters("  ");
        writer.writeStartElement("person");
        if (person.id != null) writer.writeAttribute("id", person.id);
        writer.writeCharacters("\n");

        if (person.firstName != null) writeText(writer, "firstname", person.firstName, 4);
        if (person.lastName != null) writeText(writer, "surname", person.lastName, 4);
        if (person.gender != null) writeText(writer, "gender", person.gender, 4);

        if (person.spouseRef != null) {
            writeValue(writer, "spouse", person.spouseRef, 4);
        } else if (person.noSpouse) {
            writeStatus(writer, "spouse", "none");
        }

        if (!person.parentRefs.isEmpty()) {
            writeContainerStart(writer, "parents", 4);
            for (String ref : person.parentRefs) writeValue(writer, "parent", ref, 6);
            writeContainerEnd(writer, 4);
        } else if (person.parentsUnknown) {
            writeStatus(writer, "parents", "unknown");
        }

        if (!person.siblingRefs.isEmpty()) {
            writeContainerStart(writer, "siblings", 4);
            for (Map.Entry<String, String> entry : person.siblingRefs.entrySet()) {
                writeValue(writer, entry.getValue(), entry.getKey(), 6);
            }
            writeContainerEnd(writer, 4);
        }

        if (!person.childRefs.isEmpty()) {
            writeContainerStart(writer, "children", 4);
            for (String ref : person.childRefs) writeValue(writer, "child", ref, 6);
            writeContainerEnd(writer, 4);
        }

        for (int count : person.childrenNumberClaims) {
            writeValue(writer, "children-number", String.valueOf(count), 4);
        }
        for (int count : person.siblingsNumberClaims) {
            writeValue(writer, "siblings-number", String.valueOf(count), 4);
        }

        writer.writeCharacters("  ");
        writer.writeEndElement();
        writer.writeCharacters("\n");
    }

    private static void writeStatus(XMLStreamWriter writer, String name, String status)
        throws XMLStreamException {
        writer.writeCharacters("    ");
        writer.writeEmptyElement(name);
        writer.writeAttribute("status", status);
        writer.writeCharacters("\n");
    }

    private static void writeContainerStart(
        XMLStreamWriter writer, String name, int indent
    ) throws XMLStreamException {
        writer.writeCharacters(" ".repeat(indent));
        writer.writeStartElement(name);
        writer.writeCharacters("\n");
    }

    private static void writeContainerEnd(
        XMLStreamWriter writer, int indent
    ) throws XMLStreamException {
        writer.writeCharacters(" ".repeat(indent));
        writer.writeEndElement();
        writer.writeCharacters("\n");
    }

    private static void writeText(
        XMLStreamWriter writer, String name, String value, int indent
    ) throws XMLStreamException {
        writer.writeCharacters(" ".repeat(indent));
        writer.writeStartElement(name);
        writer.writeCharacters(value);
        writer.writeEndElement();
        writer.writeCharacters("\n");
    }

    private static void writeValue(
        XMLStreamWriter writer, String name, String value, int indent
    ) throws XMLStreamException {
        writer.writeCharacters(" ".repeat(indent));
        writer.writeEmptyElement(name);
        writer.writeAttribute("value", value);
        writer.writeCharacters("\n");
    }
}
