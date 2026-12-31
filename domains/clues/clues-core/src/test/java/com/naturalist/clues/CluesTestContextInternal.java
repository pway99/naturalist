package com.naturalist.clues;

import com.naturalist.arachnids.catalog.ArachnidsOrganismPages;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.traits.EolTraitQuery;
import com.naturalist.catalog.EntityRelations;
import com.naturalist.catalog.OrganismPages;
import com.naturalist.catalog.RelationshipGraph;
import com.naturalist.insects.catalog.InsectsOrganismPages;
import com.naturalist.insects.catalog.InsectsRelations;
import com.naturalist.plants.catalog.PlantsOrganismPages;
import com.naturalist.plants.catalog.PlantsRelations;
import com.naturalist.resilience.Resilience;
import com.naturalist.test.context.Provisions;
import com.naturalist.test.context.TestContext;
import com.naturalist.vertebrates.catalog.VertebratesOrganismPages;

import java.util.List;

/**
 * The test context of {@code com.naturalist.clues}. {@link ClueQuery} is built here, since the graph cannot resolve its
 * list of organism domains or the {@link RelationshipGraph}, which production composes: it gets the organism domains'
 * own pages and links, over the test catalogue, and EOL's sample records. The resilience facade is insects' default,
 * which runs each call on the test's own thread, so the N+1 gate sees every read.
 */
public class CluesTestContextInternal extends TestContext {

    public CluesTestContextInternal() {
    }

    @Override
    protected void provisions(Provisions p) {
        p.provide(ClueQuery.class, g -> new ClueQueryImpl(
                List.<OrganismPages>of(g.get(InsectsOrganismPages.class), g.get(ArachnidsOrganismPages.class),
                        g.get(PlantsOrganismPages.class), g.get(VertebratesOrganismPages.class)),
                new RelationshipGraph(
                        List.<EntityRelations>of(g.get(InsectsRelations.class), g.get(PlantsRelations.class)),
                        g.get(Resilience.class)),
                g.get(EolTraitQuery.class), g.get(EolHierarchyQuery.class), g.get(Resilience.class)));
    }
}
