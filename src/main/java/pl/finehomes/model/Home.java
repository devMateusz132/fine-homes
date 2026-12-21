package pl.finehomes.model;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Niezmienny dom gracza. Każda zmiana (nazwa, opis, udostępnienia) tworzy nowy obiekt,
 * dzięki czemu rejestr w pamięci nigdy nie zawiera częściowo zmienionych danych.
 *
 * @param id          unikalny identyfikator domu
 * @param owner       UUID właściciela
 * @param name        nazwa w pisowni podanej przez gracza
 * @param position    świat, współrzędne i kierunek patrzenia
 * @param createdAt   data utworzenia (milisekundy od epoki)
 * @param description opis domu, pusty tekst oznacza brak opisu
 * @param sharedWith  UUID graczy, którym udostępniono dom
 */
public record Home(UUID id, UUID owner, String name, HomePosition position, long createdAt, String description,
                   Set<UUID> sharedWith) {

    public Home {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(position, "position");
        description = description == null ? "" : description;
        sharedWith = Set.copyOf(sharedWith);
    }

    /** Klucz nazwy bez rozróżniania wielkości liter. */
    public String key() {
        return HomeNames.key(name);
    }

    public boolean hasDescription() {
        return !description.isEmpty();
    }

    public boolean isShared() {
        return !sharedWith.isEmpty();
    }

    public boolean isSharedWith(UUID player) {
        return sharedWith.contains(player);
    }

    public boolean isOwnedBy(UUID player) {
        return owner.equals(player);
    }

    public Home withName(String newName) {
        return new Home(id, owner, newName, position, createdAt, description, sharedWith);
    }

    public Home withDescription(String newDescription) {
        return new Home(id, owner, name, position, createdAt, newDescription, sharedWith);
    }

    public Home withShare(UUID target) {
        Set<UUID> copy = new HashSet<>(sharedWith);
        copy.add(target);
        return new Home(id, owner, name, position, createdAt, description, copy);
    }

    public Home withoutShare(UUID target) {
        Set<UUID> copy = new HashSet<>(sharedWith);
        copy.remove(target);
        return new Home(id, owner, name, position, createdAt, description, copy);
    }
}
