package com.naturalist.ecology.journal;

/** Where the naturalist looked when they spotted something. */
public enum LookedWhere {

    UNDER_A_LEAF("under a leaf"),
    ON_A_PLANT("on a plant"),
    IN_THE_SOIL("in the soil"),
    ON_THE_GROUND("on the ground"),
    IN_A_TREE("in a tree"),
    IN_THE_AIR("in the air");

    private final String label;

    LookedWhere(String label) {
        this.label = label;
    }

    /** The words a page shows. */
    public String label() {
        return label;
    }
}
