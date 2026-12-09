package com.naturalist.clades;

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
 * MyBatis mapper for the {@code clade} table and its {@code clade_lower_boundary} child. Snake_case columns auto-map
 * to camelCase fields; the lower boundaries are loaded in one batched query keyed on the clade-name set, and inserted
 * with a nested-select of the {@code clade_id} from the clade name.
 */
@Mapper
interface CladeInfoMapper {

    String COLUMNS = """
            name, display_name, placement_kind, eol_node,
            description_preschool, description_elementary, description_secondary, description_university
            """;

    // ── parent reads ─────────────────────────────────────────────────────────
    @Select("SELECT " + COLUMNS + " FROM clade WHERE name = #{name}")
    CladeInfoDbo selectByName(String name);

    @Select("""
            <script>
            SELECT name, display_name, placement_kind, eol_node,
                   description_preschool, description_elementary, description_secondary, description_university
            FROM clade WHERE name IN
            <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>
            </script>
            """)
    List<CladeInfoDbo> selectByNameSet(@Param("names") Collection<String> names);

    /** Every clade whose own node (bookmark or upper boundary) or any lower boundary is one of {@code nodes}. */
    @Select("""
            <script>
            SELECT name, display_name, placement_kind, eol_node,
                   description_preschool, description_elementary, description_secondary, description_university
            FROM clade WHERE eol_node IN
            <foreach item='n' collection='nodes' open='(' separator=',' close=')'>#{n}</foreach>
            OR id IN (SELECT clade_id FROM clade_lower_boundary WHERE eol_node IN
            <foreach item='n' collection='nodes' open='(' separator=',' close=')'>#{n}</foreach>)
            </script>
            """)
    List<CladeInfoDbo> selectByEolNodes(@Param("nodes") Collection<String> nodes);

    @Select("SELECT " + COLUMNS + " FROM clade ORDER BY name LIMIT #{limit} OFFSET #{offset}")
    List<CladeInfoDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM clade ORDER BY name OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    // ── child read (one batched query; projects clade.name for grouping) ──
    @Select("""
            <script>
            SELECT c.name AS clade_name, lb.eol_node
            FROM clade_lower_boundary lb JOIN clade c ON c.id = lb.clade_id
            WHERE c.name IN
            <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>
            </script>
            """)
    List<CladeLowerBoundaryDbo> selectLowerBoundaries(@Param("names") Collection<String> names);

    // ── parent writes ────────────────────────────────────────────────────────
    @Insert("""
            INSERT INTO clade (name, display_name, placement_kind, eol_node,
                description_preschool, description_elementary, description_secondary, description_university)
            VALUES (#{name}, #{displayName}, #{placementKind}, #{eolNode},
                #{descriptionPreschool}, #{descriptionElementary}, #{descriptionSecondary}, #{descriptionUniversity})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    void insert(CladeInfoDbo dbo);

    @Update("""
            UPDATE clade SET display_name = #{displayName}, placement_kind = #{placementKind}, eol_node = #{eolNode},
                description_preschool = #{descriptionPreschool},
                description_elementary = #{descriptionElementary},
                description_secondary = #{descriptionSecondary},
                description_university = #{descriptionUniversity}
            WHERE name = #{name}
            """)
    int updateByName(CladeInfoDbo dbo);

    // ── child writes (nested-select the clade_id from the name) ─────────────
    @Insert("""
            INSERT INTO clade_lower_boundary (clade_id, eol_node)
            SELECT id, #{eolNode} FROM clade WHERE name = #{cladeName}
            """)
    int insertLowerBoundary(CladeLowerBoundaryDbo dbo);

    @Delete("DELETE FROM clade_lower_boundary WHERE clade_id = (SELECT id FROM clade WHERE name = #{name})")
    void deleteLowerBoundaries(String name);
}
