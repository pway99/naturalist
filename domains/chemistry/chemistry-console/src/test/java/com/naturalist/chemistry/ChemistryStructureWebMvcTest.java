package com.naturalist.chemistry;

import com.naturalist.data.NaturalistTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A compound whose depiction CDK can build in 3D answers a molfile at {@code structure.sdf}, and its page carries
 * the 3D viewer. One it cannot build (calcium carbonate fails CDK's force field) answers 404, and its page shows
 * the 2D depiction alone.
 */
@WebMvcTest
class ChemistryStructureWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = ChemistryControllerTestConfig.DATABASE;

    @Autowired
    MockMvc mockMvc;

    @Test
    void structure_buildableDepiction_answersA3dMolfile() throws Exception {
        mockMvc.perform(get("/chemistry/thymol/structure.sdf"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("chemical/x-mdl-sdfile"))
                .andExpect(content().string(containsString("V2000")))
                .andExpect(content().string(containsString("M  END")));
    }

    @Test
    void structure_saltWithSeveralFragments_answersEveryAtom() throws Exception {
        // potassium sulfate: two K+ ions and a sulfate, each fragment placed beside the last
        mockMvc.perform(get("/chemistry/potassium-sulfate/structure.sdf"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("  7  4  0  0  0  0  0  0  0  0999 V2000")));
    }

    @Test
    void structure_ionMm2HasNoAtomTypeFor_isBuiltWithMmff94() throws Exception {
        // calcium carbonate: MM2 has no carbonate oxygen, so the carbonate is built with MMFF94
        mockMvc.perform(get("/chemistry/calcium-carbonate/structure.sdf"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("  5  3  0  0  0  0  0  0  0  0999 V2000")));
    }

    @Test
    void structure_hydrate_placesEachWaterBesideTheSalt() throws Exception {
        // calcium sulfate dihydrate: Ca2+, sulfate and two waters; CDK cannot build a one-heavy-atom fragment
        mockMvc.perform(get("/chemistry/calcium-sulfate-dihydrate/structure.sdf"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(" 12  8  0  0  0  0  0  0  0  0999 V2000")));
    }

    @Test
    void structure_noDepiction_isNotFound() throws Exception {
        mockMvc.perform(get("/chemistry/unobtainium-oxide/structure.sdf"))
                .andExpect(status().isNotFound());
    }

    @Test
    void detail_carriesThe2dAnd3dTabsOnlyWhenADepictionExists() throws Exception {
        mockMvc.perform(get("/chemistry/thymol"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-structure-url=\"/chemistry/thymol/structure.sdf\"")))
                .andExpect(content().string(containsString("id=\"structure-tab-3d\"")))
                .andExpect(content().string(containsString("data-viewer-src=\"/js/vendor/3dmol/3Dmol-min.js\"")));
        // urea has no stored depiction, so its page has neither a drawing nor tabs
        mockMvc.perform(get("/chemistry/urea"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("depiction.svg"))))
                .andExpect(content().string(not(containsString("data-structure-url"))))
                .andExpect(content().string(not(containsString("role=\"tablist\""))));
    }
}
