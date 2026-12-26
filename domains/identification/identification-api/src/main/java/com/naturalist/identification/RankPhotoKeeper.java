package com.naturalist.identification;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.photos.PhotoId;

import java.util.List;
import java.util.Set;

/**
 * An organism domain that holds photos on its ranks: the port {@link RankPhotoCommand} moves a photo through,
 * implemented beside the domain's {@link IdentificationReceiver}. It only finds, keeps and removes: who may move a
 * photo is the command's to decide.
 *
 * @param <P> what the domain needs to take a found photo off its rank
 */
public interface RankPhotoKeeper<P> {

    /** The catalog domain whose ranks this keeper holds. */
    DomainId domain();

    /** Whether the catalogue holds {@code rank}. */
    boolean holds(EntityRef rank);

    /**
     * The photo on each of {@code subjects} that has it, all in one read; a subject without it is absent, and whether
     * the catalogue holds a subject is not asked. A photo that cannot be read is there with no
     * {@link FoundRankPhoto#photo()}: one whose observation is missing can still be taken off, one whose own row is
     * invalid is refused by {@link #remove}.
     */
    List<FoundRankPhoto<P>> find(Set<EntityRef> subjects, PhotoId photo);

    /**
     * Keeps {@code photo} on its subject in one transaction of this domain, with its own new observation when it is
     * sighted and none when it is not. A photo already on the subject is left as it is: that is read here, not taken
     * from {@link #find}, because creating the subject may have waited on a model call since. The subject is one the
     * catalogue holds, which the caller has made sure of.
     */
    void keep(RankPhoto photo);

    /**
     * Takes a found photo off its subject in one transaction of this domain, with its observation only when no other
     * photo was under it when it was found. Rows that are gone by now are skipped.
     */
    void remove(FoundRankPhoto<P> found);
}
