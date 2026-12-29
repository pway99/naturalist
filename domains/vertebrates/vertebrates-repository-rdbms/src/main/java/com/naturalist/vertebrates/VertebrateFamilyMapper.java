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
 * MyBatis mapper for the {@code vertebrate_family} table and its {@code vertebrate_family_common_name} child.
 * Reads JOIN {@code vertebrate_order} to project the parent order's {@code name} (so {@code order_id}
 * never surfaces); the common-name child is loaded in one batched query keyed on the family-name
 * set. Writes nested-select {@code order_id} from the order name, so a missing parent inserts zero
 * rows (the adapter turns that into {@code EntityNotFoundException}) and no generated id is threaded.
 */
@Mapper
interface VertebrateFamilyMapper {

    String COLUMNS = """
            f.name, o.name AS order_name, f.taxonomic_family, f.placed_in,
            f.description_preschool, f.description_elementary, f.description_secondary, f.description_university, f.eol_page_id
            """;

    String FROM = " FROM vertebrate_family f JOIN vertebrate_order o ON o.id = f.order_id ";

    // ── parent reads ─────────────────────────────────────────────────────────
    @Select("SELECT " + COLUMNS + FROM + " WHERE f.name = #{name}")
    VertebrateFamilyDbo selectByName(String name);

    @Select("""
            <script>
            SELECT f.name, o.name AS order_name, f.taxonomic_family, f.placed_in,
                   f.description_preschool, f.description_elementary, f.description_secondary, f.description_university, f.eol_page_id
            FROM vertebrate_family f JOIN vertebrate_order o ON o.id = f.order_id
            WHERE f.name IN
            <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>
            </script>
            """)
    List<VertebrateFamilyDbo> selectByNameSet(@Param("names") Collection<String> names);

    @Select("SELECT " + COLUMNS + FROM + " WHERE o.name = #{orderName} ORDER BY f.name")
    List<VertebrateFamilyDbo> selectByOrderName(String orderName);

    @Select("<script>SELECT " + COLUMNS + FROM
            + "WHERE o.name IN <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>"
            + " ORDER BY f.name</script>")
    List<VertebrateFamilyDbo> selectByOrderNames(@Param("names") Collection<String> orderNames);

    @Select("SELECT " + COLUMNS + FROM + " ORDER BY f.name LIMIT #{limit} OFFSET #{offset}")
    List<VertebrateFamilyDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM vertebrate_family ORDER BY name OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    // ── child reads (one batched query; project vertebrate_family.name for grouping) ──
    @Select("""
            <script>
            SELECT f.name AS family_name, cn.label, cn.locale
            FROM vertebrate_family_common_name cn JOIN vertebrate_family f ON f.id = cn.family_id
            WHERE f.name IN
            <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>
            </script>
            """)
    List<VertebrateFamilyCommonNameDbo> selectCommonNames(@Param("names") Collection<String> names);

    // ── parent writes (nested-select the order_id from the order name) ───────
    @Insert("""
            INSERT INTO vertebrate_family (name, order_id, taxonomic_family, placed_in,
                description_preschool, description_elementary, description_secondary, description_university, eol_page_id)
            SELECT #{name}, id, #{taxonomicFamily}, #{placedIn},
                #{descriptionPreschool}, #{descriptionElementary}, #{descriptionSecondary}, #{descriptionUniversity}, #{eolPageId}
            FROM vertebrate_order WHERE name = #{orderName}
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(VertebrateFamilyDbo dbo);

    @Update("""
            UPDATE vertebrate_family SET
                order_id = (SELECT id FROM vertebrate_order WHERE name = #{orderName}),
                taxonomic_family = #{taxonomicFamily},
                placed_in = #{placedIn},
                description_preschool = #{descriptionPreschool},
                description_elementary = #{descriptionElementary},
                description_secondary = #{descriptionSecondary},
                description_university = #{descriptionUniversity},
                eol_page_id = #{eolPageId}
            WHERE name = #{name}
            """)
    int updateByName(VertebrateFamilyDbo dbo);

    // ── child writes (nested-select the family_id from the name) ─────────────
    @Insert("""
            INSERT INTO vertebrate_family_common_name (family_id, label, locale)
            SELECT id, #{label}, #{locale} FROM vertebrate_family WHERE name = #{familyName}
            """)
    int insertCommonName(VertebrateFamilyCommonNameDbo dbo);

    @Delete("DELETE FROM vertebrate_family_common_name WHERE family_id = (SELECT id FROM vertebrate_family WHERE name = #{name})")
    void deleteCommonNames(String name);

    /** The rows whose EOL page is one of {@code pages}, in one select. */
    @Select("<script>SELECT " + COLUMNS + FROM
            + "WHERE f.eol_page_id IN <foreach item='p' collection='pages' open='(' separator=',' close=')'>#{p}</foreach>"
            + " ORDER BY f.name</script>")
    List<VertebrateFamilyDbo> selectByEolPages(@Param("pages") Collection<String> pages);
}
