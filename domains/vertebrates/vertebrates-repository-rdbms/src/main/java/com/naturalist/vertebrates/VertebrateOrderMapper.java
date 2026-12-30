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
 * MyBatis mapper for the {@code vertebrate_order} table (top of the rank chain — no upward FK) and its
 * {@code vertebrate_order_common_name} child. Snake_case columns auto-map to camelCase fields; the
 * common-name child is loaded in one batched query keyed on the order-name set. Child inserts
 * nested-select the {@code order_id} from the order name, so no generated id is threaded back.
 */
@Mapper
interface VertebrateOrderMapper {

    String COLUMNS = """
            name, vertebrate_group, taxonomic_order, placed_in,
            description_preschool, description_elementary, description_secondary, description_university, eol_page_id
            """;

    // ── parent reads ─────────────────────────────────────────────────────────
    @Select("SELECT " + COLUMNS + " FROM vertebrate_order WHERE name = #{name}")
    VertebrateOrderDbo selectByName(String name);

    @Select("""
            <script>
            SELECT name, vertebrate_group, taxonomic_order, placed_in,
                   description_preschool, description_elementary, description_secondary, description_university, eol_page_id
            FROM vertebrate_order WHERE name IN
            <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>
            </script>
            """)
    List<VertebrateOrderDbo> selectByNameSet(@Param("names") Collection<String> names);

    @Select("SELECT " + COLUMNS + " FROM vertebrate_order WHERE vertebrate_group = #{group} ORDER BY name")
    List<VertebrateOrderDbo> selectByGroup(String group);

    @Select("SELECT " + COLUMNS + " FROM vertebrate_order ORDER BY name LIMIT #{limit} OFFSET #{offset}")
    List<VertebrateOrderDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM vertebrate_order ORDER BY name OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    // ── child reads (one batched query; project vertebrate_order.name for grouping) ──
    @Select("""
            <script>
            SELECT o.name AS order_name, cn.label, cn.locale
            FROM vertebrate_order_common_name cn JOIN vertebrate_order o ON o.id = cn.order_id
            WHERE o.name IN
            <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>
            </script>
            """)
    List<VertebrateOrderCommonNameDbo> selectCommonNames(@Param("names") Collection<String> names);

    // ── parent writes ────────────────────────────────────────────────────────
    @Insert("""
            INSERT INTO vertebrate_order (name, vertebrate_group, taxonomic_order, placed_in,
                description_preschool, description_elementary, description_secondary, description_university, eol_page_id)
            VALUES (#{name}, #{vertebrateGroup}, #{taxonomicOrder}, #{placedIn},
                #{descriptionPreschool}, #{descriptionElementary}, #{descriptionSecondary}, #{descriptionUniversity}, #{eolPageId})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    void insert(VertebrateOrderDbo dbo);

    @Update("""
            UPDATE vertebrate_order SET vertebrate_group = #{vertebrateGroup}, taxonomic_order = #{taxonomicOrder}, placed_in = #{placedIn},
                description_preschool = #{descriptionPreschool},
                description_elementary = #{descriptionElementary},
                description_secondary = #{descriptionSecondary},
                description_university = #{descriptionUniversity},
                eol_page_id = #{eolPageId}
            WHERE name = #{name}
            """)
    int updateByName(VertebrateOrderDbo dbo);

    // ── child writes (nested-select the order_id from the name) ──────────────
    @Insert("""
            INSERT INTO vertebrate_order_common_name (order_id, label, locale)
            SELECT id, #{label}, #{locale} FROM vertebrate_order WHERE name = #{orderName}
            """)
    int insertCommonName(VertebrateOrderCommonNameDbo dbo);

    @Delete("DELETE FROM vertebrate_order_common_name WHERE order_id = (SELECT id FROM vertebrate_order WHERE name = #{name})")
    void deleteCommonNames(String name);

    /** The rows whose EOL page is one of {@code pages}, in one select. */
    @Select("<script>SELECT " + COLUMNS + " FROM vertebrate_order WHERE eol_page_id IN "
            + "<foreach item='p' collection='pages' open='(' separator=',' close=')'>#{p}</foreach>"
            + " ORDER BY name</script>")
    List<VertebrateOrderDbo> selectByEolPages(@Param("pages") Collection<String> pages);
}
