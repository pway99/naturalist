package com.naturalist.authority.eol.traits;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/**
 * MyBatis mapper for {@code eol_traits.metadata}. Reads join {@code term} for the URIs and {@code literal} for the
 * text; writes take the ids the adapter resolved.
 */
@Mapper
interface EolTraitMetadataMapper {

    String COLUMNS = " m.id, m.metadata_pk, m.value_kind, m.measurement, m.normal_measurement, pt.uri AS predicate_uri,"
            + " vt.uri AS value_term_uri, l.text AS literal, ut.uri AS units_uri, nut.uri AS normal_units_uri ";

    String FROM = " FROM eol_traits.metadata m"
            + " JOIN eol_traits.term pt ON pt.id = m.predicate_id"
            + " LEFT JOIN eol_traits.term vt ON vt.id = m.value_term_id"
            + " LEFT JOIN eol_traits.literal l ON l.id = m.literal_id"
            + " LEFT JOIN eol_traits.term ut ON ut.id = m.units_id"
            + " LEFT JOIN eol_traits.term nut ON nut.id = m.normal_units_id ";

    // ── reads ────────────────────────────────────────────────────────────────
    @Select("SELECT" + COLUMNS + FROM + "WHERE m.metadata_pk = #{slug}")
    EolTraitMetadataDbo selectBySlug(String slug);

    @Select("<script>SELECT" + COLUMNS + FROM
            + "WHERE m.metadata_pk IN <foreach item='s' collection='slugs' open='(' separator=',' close=')'>#{s}</foreach>"
            + " ORDER BY m.metadata_pk</script>")
    List<EolTraitMetadataDbo> selectBySlugSet(@Param("slugs") Collection<String> slugs);

    @Select("SELECT" + COLUMNS + FROM + "ORDER BY m.metadata_pk LIMIT #{limit} OFFSET #{offset}")
    List<EolTraitMetadataDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM eol_traits.metadata ORDER BY metadata_pk OFFSET #{skip} LIMIT #{window}
            ) w
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Select("SELECT id FROM eol_traits.metadata WHERE metadata_pk = #{slug}")
    Integer selectIdBySlug(String slug);

    @Select("<script>SELECT id, uri FROM eol_traits.term WHERE uri IN"
            + " <foreach item='u' collection='uris' open='(' separator=',' close=')'>#{u}</foreach></script>")
    List<EolTermRef> selectTermIds(@Param("uris") Collection<String> uris);

    // ── writes ───────────────────────────────────────────────────────────────
    @Insert("""
            INSERT INTO eol_traits.metadata (metadata_pk, predicate_id, value_kind, value_term_id, literal_id,
                measurement, units_id, normal_measurement, normal_units_id)
            VALUES (#{metadataPk}, #{predicateId}, #{valueKind}, CAST(#{valueTermId} AS INT), CAST(#{literalId} AS INT),
                CAST(#{measurement} AS TEXT), CAST(#{unitsId} AS INT), CAST(#{normalMeasurement} AS NUMERIC),
                CAST(#{normalUnitsId} AS INT))
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(EolTraitMetadataDbo dbo);

    @Update("""
            UPDATE eol_traits.metadata SET
                predicate_id = #{predicateId},
                value_kind = #{valueKind},
                value_term_id = CAST(#{valueTermId} AS INT),
                literal_id = CAST(#{literalId} AS INT),
                measurement = CAST(#{measurement} AS TEXT),
                units_id = CAST(#{unitsId} AS INT),
                normal_measurement = CAST(#{normalMeasurement} AS NUMERIC),
                normal_units_id = CAST(#{normalUnitsId} AS INT)
            WHERE id = #{id}
            """)
    int updateById(EolTraitMetadataDbo dbo);
}
