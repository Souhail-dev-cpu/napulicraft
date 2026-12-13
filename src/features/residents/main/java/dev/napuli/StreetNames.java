package dev.napuli;

import java.util.SplittableRandom;

/** Names are independent of appearance, occupation and dialogue. */
final class StreetNames {
    private record Names(String girl, String boy, String family) {}
    private static final Names[] NAMES = {
        new Names("Amina", "Yassin", "El Amrani"), new Names("Fatou", "Moussa", "Diop"),
        new Names("Sofia", "Andrei", "Popescu"), new Names("Mei", "Jun", "Chen"),
        new Names("Giulia", "Samuel", "Mensah"), new Names("Sara", "Omar", "Hassan"),
        new Names("Anya", "Maksym", "Koval"), new Names("Bianca", "Mateo", "García"),
        new Names("Maya", "Arjun", "Patel"), new Names("Yuna", "Minho", "Kim"),
        new Names("Arianna", "Luca", "Rossi"), new Names("Miriam", "Karim", "Ben Ali"),
        new Names("Ada", "David", "Okafor"), new Names("Nadia", "Adam", "Khan"),
        new Names("Linh", "Minh", "Nguyễn"), new Names("Elisa", "Marco", "Silva"),
        new Names("Noemi", "Daniel", "Santos"), new Names("Rina", "Hiro", "Sato"),
        new Names("Diana", "Elias", "Haddad"), new Names("Isabella", "Diego", "Ramírez"),
        new Names("Lea", "Amir", "Cohen"), new Names("Emma", "Noah", "Brown"),
        new Names("Alina", "Ivan", "Petrov"), new Names("Luna", "Andrea", "Perera")
    };

    static String choose(SplittableRandom random, boolean female, String local) {
        if (random.nextInt(3) != 0) return local;
        var name = NAMES[random.nextInt(NAMES.length)];
        String given = female ? name.girl() : name.boy();
        int split = local.indexOf(' ');
        return switch (random.nextInt(4)) {
            case 0 -> local.substring(0, split) + " " + name.family();
            case 1 -> given + local.substring(split);
            default -> given + " " + name.family();
        };
    }

    private StreetNames() {}
}
