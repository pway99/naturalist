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
 * MyBatis mapper for the {@code arachnid_order} table (top of the rank chain — no upward FK) and its
 * {@code arachnid_order_common_name} child. Snake_case columns auto-map to camelCase fields; the
 * common-name child is loaded in one batched query keyed on the order-name set. Child inserts
 * nested-select the {@code order_id} from the order name, so no generated id is threaded back.
 */
@Mapper
interface ArachnidOrderMapper {

    String COLUMNS = """
            name, taxonomic_order, placed_in,
            description_preschool, description_elementary, description_secondary, description_university, eol_page_id
            """;

    // ── parent reads ─────────────────────────────────────────────────────────
    @Select("SELECT " + COLUMNS + " FROM arachnid_order WHERE name = #{name}")
    ArachnidOrderDbo selectByName(String name);

    @Select("""
            <script>
            SELECT name, taxonomic_order, placed_in,
                   description_preschool, description_elementary, description_secondary, description_university, eol_page_id
            FROM arachnid_order WHERE name IN
            <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>
            </script>
            """)
    List<ArachnidOrderDbo> selectByNameSet(@Param("names") Collection<String> names);

    /** The rows whose EOL page is one of {@code pages}, in one select. */
    @Select("<script>SELECT " + COLUMNS + " FROM arachnid_order WHERE eol_page_id IN "
            + "<foreach item='p' collection='pages' open='(' separator=',' close=')'>#{p}</foreach>"
            + " ORDER BY name</script>")
    List<ArachnidOrderDbo> selectByEolPages(@Param("pages") Collection<String> pages);

    @Select("SELECT " + COLUMNS + " FROM arachnid_order ORDER BY name LIMIT #{limit} OFFSET #{offset}")
    List<ArachnidOrderDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM arachnid_order ORDER BY name OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    // ── child reads (one batched query; project arachnid_order.name for grouping) ──
    @Select("""
            <script>
            SELECT o.name AS order_name, cn.label, cn.locale
            FROM arachnid_order_common_name cn JOIN arachnid_order o ON o.id = cn.order_id
            WHERE o.name IN
            <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>
            </script>
            """)
    List<ArachnidOrderCommonNameDbo> selectCommonNames(@Param("names") Collection<String> names);

    // ── parent writes ────────────────────────────────────────────────────────
    @Insert("""
            INSERT INTO arachnid_order (name, taxonomic_order, placed_in,
                description_preschool, description_elementary, description_secondary, description_university, eol_page_id)
            VALUES (#{name}, #{taxonomicOrder}, #{placedIn},
                #{descriptionPreschool}, #{descriptionElementary}, #{descriptionSecondary}, #{descriptionUniversity}, #{eolPageId})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    void insert(ArachnidOrderDbo dbo);

    @Update("""
            UPDATE arachnid_order SET taxonomic_order = #{taxonomicOrder}, placed_in = #{placedIn},
                description_preschool = #{descriptionPreschool},
                description_elementary = #{descriptionElementary},
                description_secondary = #{descriptionSecondary},
                description_university = #{descriptionUniversity},
                eol_page_id = #{eolPageId}
            WHERE name = #{name}
            """)
    int updateByName(ArachnidOrderDbo dbo);

    // ── child writes (nested-select the order_id from the name) ──────────────
    @Insert("""
            INSERT INTO arachnid_order_common_name (order_id, label, locale)
            SELECT id, #{label}, #{locale} FROM arachnid_order WHERE name = #{orderName}
            """)
    int insertCommonName(ArachnidOrderCommonNameDbo dbo);

    @Delete("DELETE FROM arachnid_order_common_name WHERE order_id = (SELECT id FROM arachnid_order WHERE name = #{name})")
    void deleteCommonNames(String name);
}
