package com.naturalist.arachnids;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/**
 * MyBatis mapper for the {@code arachnid_species} table and its
 * {@code arachnid_species_common_name} child. Reads JOIN
 * {@code arachnid_genus} to project the parent genus's {@code name}; the children are loaded in
 * one batched query keyed on the species-name set. Writes nested-select {@code genus_id} from the
 * genus name, so a missing parent inserts zero rows.
 */
@Mapper
interface ArachnidSpeciesMapper {

    String COLUMNS = """
            s.name, g.name AS genus_name, s.epithet, s.hunting_strategy, s.sighting_notes,
            s.description_preschool, s.description_elementary, s.description_secondary, s.description_university, s.eol_page_id
            """;

    String FROM = " FROM arachnid_species s JOIN arachnid_genus g ON g.id = s.genus_id ";

    // ── parent reads ─────────────────────────────────────────────────────────
    @Select("SELECT " + COLUMNS + FROM + " WHERE s.name = #{name}")
    ArachnidSpeciesDbo selectByName(String name);

    @Select("""
            <script>
            SELECT s.name, g.name AS genus_name, s.epithet, s.hunting_strategy, s.sighting_notes,
                   s.description_preschool, s.description_elementary, s.description_secondary, s.description_university, s.eol_page_id
            FROM arachnid_species s JOIN arachnid_genus g ON g.id = s.genus_id
            WHERE s.name IN
            <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>
            </script>
            """)
    List<ArachnidSpeciesDbo> selectByNameSet(@Param("names") Collection<String> names);

    /** The rows whose EOL page is one of {@code pages}, in one select. */
    @Select("<script>SELECT " + COLUMNS + FROM
            + "WHERE s.eol_page_id IN <foreach item='p' collection='pages' open='(' separator=',' close=')'>#{p}</foreach>"
            + " ORDER BY s.name</script>")
    List<ArachnidSpeciesDbo> selectByEolPages(@Param("pages") Collection<String> pages);

    @Select("SELECT " + COLUMNS + FROM + " WHERE g.name = #{genusName} ORDER BY s.name")
    List<ArachnidSpeciesDbo> selectByGenusName(String genusName);

    @Select("""
            <script>
            SELECT s.name, g.name AS genus_name, s.epithet, s.hunting_strategy, s.sighting_notes,
                   s.description_preschool, s.description_elementary, s.description_secondary, s.description_university, s.eol_page_id
            FROM arachnid_species s JOIN arachnid_genus g ON g.id = s.genus_id
            WHERE g.name IN
            <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>
            ORDER BY s.name
            </script>
            """)
    List<ArachnidSpeciesDbo> selectByGenusNames(@Param("names") Collection<String> genusNames);

    @Select("SELECT " + COLUMNS + FROM + " ORDER BY s.name LIMIT #{limit} OFFSET #{offset}")
    List<ArachnidSpeciesDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM arachnid_species ORDER BY name OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    // ── child reads (one batched query each; project arachnid_species.name for grouping) ──
    @Select("""
            <script>
            SELECT s.name AS species_name, cn.label, cn.locale
            FROM arachnid_species_common_name cn JOIN arachnid_species s ON s.id = cn.species_id
            WHERE s.name IN
            <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>
            </script>
            """)
    List<ArachnidSpeciesCommonNameDbo> selectCommonNames(@Param("names") Collection<String> names);

    // ── parent writes (nested-select the genus_id from the genus name) ───────
    @Insert("""
            INSERT INTO arachnid_species (name, genus_id, epithet, hunting_strategy, sighting_notes,
                description_preschool, description_elementary, description_secondary, description_university, eol_page_id)
            SELECT #{name}, id, #{epithet}, #{huntingStrategy}, #{sightingNotes},
                #{descriptionPreschool}, #{descriptionElementary}, #{descriptionSecondary}, #{descriptionUniversity}, #{eolPageId}
            FROM arachnid_genus WHERE name = #{genusName}
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(ArachnidSpeciesDbo dbo);

    @Update("""
            UPDATE arachnid_species SET
                genus_id = (SELECT id FROM arachnid_genus WHERE name = #{genusName}),
                epithet = #{epithet},
                hunting_strategy = #{huntingStrategy},
                sighting_notes = #{sightingNotes},
                description_preschool = #{descriptionPreschool},
                description_elementary = #{descriptionElementary},
                description_secondary = #{descriptionSecondary},
                description_university = #{descriptionUniversity},
                eol_page_id = #{eolPageId}
            WHERE name = #{name}
            """)
    int updateByName(ArachnidSpeciesDbo dbo);

    // ── child writes (nested-select the species_id from the name) ────────────
    @Insert("""
            INSERT INTO arachnid_species_common_name (species_id, label, locale)
            SELECT id, #{label}, #{locale} FROM arachnid_species WHERE name = #{speciesName}
            """)
    int insertCommonName(ArachnidSpeciesCommonNameDbo dbo);

    @Delete("DELETE FROM arachnid_species_common_name WHERE species_id = (SELECT id FROM arachnid_species WHERE name = #{name})")
    void deleteCommonNames(String name);
}
