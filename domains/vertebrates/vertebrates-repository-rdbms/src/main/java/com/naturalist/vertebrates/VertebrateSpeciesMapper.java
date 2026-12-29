package com.naturalist.vertebrates;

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
 * MyBatis mapper for the {@code vertebrate_species} table and its
 * {@code vertebrate_species_common_name} child. Reads JOIN
 * {@code vertebrate_genus} to project the parent genus's {@code name}; the children are loaded in
 * one batched query keyed on the species-name set. Writes nested-select {@code genus_id} from the
 * genus name, so a missing parent inserts zero rows.
 */
@Mapper
interface VertebrateSpeciesMapper {

    String COLUMNS = """
            s.name, g.name AS genus_name, s.epithet,
            s.description_preschool, s.description_elementary, s.description_secondary, s.description_university, s.eol_page_id
            """;

    String FROM = " FROM vertebrate_species s JOIN vertebrate_genus g ON g.id = s.genus_id ";

    // ── parent reads ─────────────────────────────────────────────────────────
    @Select("SELECT " + COLUMNS + FROM + " WHERE s.name = #{name}")
    VertebrateSpeciesDbo selectByName(String name);

    @Select("""
            <script>
            SELECT s.name, g.name AS genus_name, s.epithet,
                   s.description_preschool, s.description_elementary, s.description_secondary, s.description_university, s.eol_page_id
            FROM vertebrate_species s JOIN vertebrate_genus g ON g.id = s.genus_id
            WHERE s.name IN
            <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>
            </script>
            """)
    List<VertebrateSpeciesDbo> selectByNameSet(@Param("names") Collection<String> names);

    @Select("SELECT " + COLUMNS + FROM + " WHERE g.name = #{genusName} ORDER BY s.name")
    List<VertebrateSpeciesDbo> selectByGenusName(String genusName);

    @Select("""
            <script>
            SELECT s.name, g.name AS genus_name, s.epithet,
                   s.description_preschool, s.description_elementary, s.description_secondary, s.description_university, s.eol_page_id
            FROM vertebrate_species s JOIN vertebrate_genus g ON g.id = s.genus_id
            WHERE g.name IN
            <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>
            ORDER BY s.name
            </script>
            """)
    List<VertebrateSpeciesDbo> selectByGenusNames(@Param("names") Collection<String> genusNames);

    @Select("SELECT " + COLUMNS + FROM + " ORDER BY s.name LIMIT #{limit} OFFSET #{offset}")
    List<VertebrateSpeciesDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM vertebrate_species ORDER BY name OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    // ── child reads (one batched query each; project vertebrate_species.name for grouping) ──
    @Select("""
            <script>
            SELECT s.name AS species_name, cn.label, cn.locale
            FROM vertebrate_species_common_name cn JOIN vertebrate_species s ON s.id = cn.species_id
            WHERE s.name IN
            <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>
            </script>
            """)
    List<VertebrateSpeciesCommonNameDbo> selectCommonNames(@Param("names") Collection<String> names);

    // ── parent writes (nested-select the genus_id from the genus name) ───────
    @Insert("""
            INSERT INTO vertebrate_species (name, genus_id, epithet,
                description_preschool, description_elementary, description_secondary, description_university, eol_page_id)
            SELECT #{name}, id, #{epithet},
                #{descriptionPreschool}, #{descriptionElementary}, #{descriptionSecondary}, #{descriptionUniversity}, #{eolPageId}
            FROM vertebrate_genus WHERE name = #{genusName}
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(VertebrateSpeciesDbo dbo);

    @Update("""
            UPDATE vertebrate_species SET
                genus_id = (SELECT id FROM vertebrate_genus WHERE name = #{genusName}),
                epithet = #{epithet},
                description_preschool = #{descriptionPreschool},
                description_elementary = #{descriptionElementary},
                description_secondary = #{descriptionSecondary},
                description_university = #{descriptionUniversity},
                eol_page_id = #{eolPageId}
            WHERE name = #{name}
            """)
    int updateByName(VertebrateSpeciesDbo dbo);

    // ── child writes (nested-select the species_id from the name) ────────────
    @Insert("""
            INSERT INTO vertebrate_species_common_name (species_id, label, locale)
            SELECT id, #{label}, #{locale} FROM vertebrate_species WHERE name = #{speciesName}
            """)
    int insertCommonName(VertebrateSpeciesCommonNameDbo dbo);

    @Delete("DELETE FROM vertebrate_species_common_name WHERE species_id = (SELECT id FROM vertebrate_species WHERE name = #{name})")
    void deleteCommonNames(String name);

    /** The rows whose EOL page is one of {@code pages}, in one select. */
    @Select("<script>SELECT " + COLUMNS + FROM
            + "WHERE s.eol_page_id IN <foreach item='p' collection='pages' open='(' separator=',' close=')'>#{p}</foreach>"
            + " ORDER BY s.name</script>")
    List<VertebrateSpeciesDbo> selectByEolPages(@Param("pages") Collection<String> pages);
}
