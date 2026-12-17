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
 * MyBatis mapper for the {@code arachnid_family} table and its {@code arachnid_family_common_name} child.
 * Reads JOIN {@code arachnid_order} to project the parent order's {@code name} (so {@code order_id}
 * never surfaces); the common-name child is loaded in one batched query keyed on the family-name
 * set. Writes nested-select {@code order_id} from the order name, so a missing parent inserts zero
 * rows (the adapter turns that into {@code EntityNotFoundException}) and no generated id is threaded.
 */
@Mapper
interface ArachnidFamilyMapper {

    String COLUMNS = """
            f.name, o.name AS order_name, f.taxonomic_family, f.hunting_strategy, f.sighting_notes,
            f.description_preschool, f.description_elementary, f.description_secondary, f.description_university, f.eol_page_id
            """;

    String FROM = " FROM arachnid_family f JOIN arachnid_order o ON o.id = f.order_id ";

    // ── parent reads ─────────────────────────────────────────────────────────
    @Select("SELECT " + COLUMNS + FROM + " WHERE f.name = #{name}")
    ArachnidFamilyDbo selectByName(String name);

    @Select("""
            <script>
            SELECT f.name, o.name AS order_name, f.taxonomic_family, f.hunting_strategy, f.sighting_notes,
                   f.description_preschool, f.description_elementary, f.description_secondary, f.description_university, f.eol_page_id
            FROM arachnid_family f JOIN arachnid_order o ON o.id = f.order_id
            WHERE f.name IN
            <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>
            </script>
            """)
    List<ArachnidFamilyDbo> selectByNameSet(@Param("names") Collection<String> names);

    /** The rows whose EOL page is one of {@code pages}, in one select. */
    @Select("<script>SELECT " + COLUMNS + FROM
            + "WHERE f.eol_page_id IN <foreach item='p' collection='pages' open='(' separator=',' close=')'>#{p}</foreach>"
            + " ORDER BY f.name</script>")
    List<ArachnidFamilyDbo> selectByEolPages(@Param("pages") Collection<String> pages);

    @Select("SELECT " + COLUMNS + FROM + " WHERE o.name = #{orderName} ORDER BY f.name")
    List<ArachnidFamilyDbo> selectByOrderName(String orderName);

    @Select("<script>SELECT " + COLUMNS + FROM
            + "WHERE o.name IN <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>"
            + " ORDER BY f.name</script>")
    List<ArachnidFamilyDbo> selectByOrderNames(@Param("names") Collection<String> orderNames);

    @Select("SELECT " + COLUMNS + FROM + " ORDER BY f.name LIMIT #{limit} OFFSET #{offset}")
    List<ArachnidFamilyDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM arachnid_family ORDER BY name OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    // ── child reads (one batched query; project arachnid_family.name for grouping) ──
    @Select("""
            <script>
            SELECT f.name AS family_name, cn.label, cn.locale
            FROM arachnid_family_common_name cn JOIN arachnid_family f ON f.id = cn.family_id
            WHERE f.name IN
            <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>
            </script>
            """)
    List<ArachnidFamilyCommonNameDbo> selectCommonNames(@Param("names") Collection<String> names);

    // ── parent writes (nested-select the order_id from the order name) ───────
    @Insert("""
            INSERT INTO arachnid_family (name, order_id, taxonomic_family, hunting_strategy, sighting_notes,
                description_preschool, description_elementary, description_secondary, description_university, eol_page_id)
            SELECT #{name}, id, #{taxonomicFamily}, #{huntingStrategy}, #{sightingNotes},
                #{descriptionPreschool}, #{descriptionElementary}, #{descriptionSecondary}, #{descriptionUniversity}, #{eolPageId}
            FROM arachnid_order WHERE name = #{orderName}
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(ArachnidFamilyDbo dbo);

    @Update("""
            UPDATE arachnid_family SET
                order_id = (SELECT id FROM arachnid_order WHERE name = #{orderName}),
                taxonomic_family = #{taxonomicFamily},
                hunting_strategy = #{huntingStrategy},
                sighting_notes = #{sightingNotes},
                description_preschool = #{descriptionPreschool},
                description_elementary = #{descriptionElementary},
                description_secondary = #{descriptionSecondary},
                description_university = #{descriptionUniversity},
                eol_page_id = #{eolPageId}
            WHERE name = #{name}
            """)
    int updateByName(ArachnidFamilyDbo dbo);

    // ── child writes (nested-select the family_id from the name) ─────────────
    @Insert("""
            INSERT INTO arachnid_family_common_name (family_id, label, locale)
            SELECT id, #{label}, #{locale} FROM arachnid_family WHERE name = #{familyName}
            """)
    int insertCommonName(ArachnidFamilyCommonNameDbo dbo);

    @Delete("DELETE FROM arachnid_family_common_name WHERE family_id = (SELECT id FROM arachnid_family WHERE name = #{name})")
    void deleteCommonNames(String name);
}
