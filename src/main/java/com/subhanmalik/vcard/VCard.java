package com.subhanmalik.vcard;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** One parsed vCard: its VERSION and its ordered list of properties. */
public final class VCard {

    private final List<VCardProperty> properties;

    public VCard(List<VCardProperty> properties) {
        this.properties = List.copyOf(properties);
    }

    public List<VCardProperty> properties() {
        return properties;
    }

    /** All properties with this name (case-insensitive), in file order. */
    public List<VCardProperty> properties(String name) {
        List<VCardProperty> out = new ArrayList<>();
        for (VCardProperty p : properties) {
            if (p.name().equalsIgnoreCase(name)) {
                out.add(p);
            }
        }
        return out;
    }

    /** The first property with this name, if any. */
    public Optional<VCardProperty> property(String name) {
        return properties(name).stream().findFirst();
    }

    /** The VERSION property value, or {@code null} when absent. */
    public String version() {
        return property("VERSION").map(VCardProperty::value).orElse(null);
    }

    /** A normalised {@link Contact} view of this card. */
    public Contact toContact() {
        return Contact.from(this);
    }

    /** Serialise this card back to vCard text (folded at 75 characters). */
    public String toVCardString() {
        return VCardWriter.write(this);
    }
}
