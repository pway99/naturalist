package com.naturalist.authority.eol.traits;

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
 * MyBatis mapper for {@code eol_traits.term} and its {@code term_parent} links. Reads aggregate the parents' URIs
 * into one column, so a term is one row; writes link parents by URI, and the adapter compares the links written with
 * the parents asked for.
 */
@Mapper
interface EolTermMapper {

    String COLUMNS = " t.id, t.slug, t.uri, t.label, t.kind,"
            + " (SELECT string_agg(p.uri, " + EolTraitLists.SEPARATOR_SQL + " ORDER BY p.uri)"
            + " FROM eol_traits.term_parent tp JOIN eol_traits.term p ON p.id = tp.parent_id"
            + " WHERE tp.term_id = t.id) AS parents ";

    String FROM = " FROM eol_traits.term t ";

    // ── reads ────────────────────────────────────────────────────────────────
    @Select("SELECT" + COLUMNS + FROM + "WHERE t.slug = #{slug}")
    EolTermDbo selectBySlug(String slug);

    @Select("<script>SELECT" + COLUMNS + FROM
            + "WHERE t.slug IN <foreach item='s' collection='slugs' open='(' separator=',' close=')'>#{s}</foreach>"
            + " ORDER BY t.slug</script>")
    List<EolTermDbo> selectBySlugSet(@Param("slugs") Collection<String> slugs);

    @Select("SELECT" + COLUMNS + FROM + "ORDER BY t.slug LIMIT #{limit} OFFSET #{offset}")
    List<EolTermDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM eol_traits.term ORDER BY slug OFFSET #{skip} LIMIT #{window}
            ) w
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Select("SELECT id FROM eol_traits.term WHERE slug = #{slug}")
    Integer selectIdBySlug(String slug);

    // ── writes ───────────────────────────────────────────────────────────────
    @Insert("""
            INSERT INTO eol_traits.term (slug, uri, label, kind)
            VALUES (#{slug}, #{uri}, CAST(#{label} AS TEXT), CAST(#{kind} AS VARCHAR))
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(EolTermDbo dbo);

    @Update("""
            UPDATE eol_traits.term SET
                uri = #{uri},
                label = CAST(#{label} AS TEXT),
                kind = CAST(#{kind} AS VARCHAR)
            WHERE id = #{id}
            """)
    int updateById(EolTermDbo dbo);

    /** Links the term to each parent the table holds; a parent URI it does not hold links nothing. */
    @Insert("<script>INSERT INTO eol_traits.term_parent (term_id, parent_id)"
            + " SELECT #{termId}, p.id FROM eol_traits.term p WHERE p.uri IN"
            + " <foreach item='u' collection='parentUris' open='(' separator=',' close=')'>#{u}</foreach></script>")
    int insertParents(@Param("termId") Integer termId, @Param("parentUris") Collection<String> parentUris);

    @Delete("DELETE FROM eol_traits.term_parent WHERE term_id = #{termId}")
    int deleteParents(@Param("termId") Integer termId);
}
