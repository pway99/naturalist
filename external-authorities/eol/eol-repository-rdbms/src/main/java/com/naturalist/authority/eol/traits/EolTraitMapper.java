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
 * MyBatis mapper for {@code eol_traits.trait} and its links {@code trait_person} and {@code trait_metadata}. One
 * select reads a whole record: it joins {@code term} for every URI and the text tables for the texts, and aggregates
 * the people and the metadata names (in their order) into one column each, so a page of records is one statement.
 * Writes take the ids the adapter resolved.
 */
@Mapper
interface EolTraitMapper {

    String SEP = EolTraitLists.SEPARATOR_SQL;

    /** The URIs of the record's people in one role, aggregated; followed by the role letter and {@code ')}. */
    String PEOPLE = " (SELECT string_agg(pp.uri, " + SEP + " ORDER BY pp.uri)"
            + " FROM eol_traits.trait_person tp JOIN eol_traits.term pp ON pp.id = tp.term_id"
            + " WHERE tp.trait_id = t.id AND tp.role = '";

    String COLUMNS = " t.id, t.trait_pk, t.page_id, t.resource_id, t.value_kind, t.object_page_id, t.measurement,"
            + " t.normal_measurement, t.sample_size,"
            + " pt.uri AS predicate_uri, vt.uri AS value_term_uri, ut.uri AS units_uri, nut.uri AS normal_units_uri,"
            + " sx.uri AS sex_uri, ls.uri AS life_stage_uri, sm.uri AS statistical_method_uri,"
            + " l.text AS literal, sn.text AS scientific_name, s.text AS source, c.text AS citation,"
            + " me.text AS method, r.text AS remarks,"
            + PEOPLE + "C')" + " AS compilers,"
            + PEOPLE + "N')" + " AS contributors,"
            + PEOPLE + "D')" + " AS determined_by,"
            + " (SELECT string_agg(md.metadata_pk, " + SEP + " ORDER BY tm.ordinal)"
            + " FROM eol_traits.trait_metadata tm JOIN eol_traits.metadata md ON md.id = tm.metadata_id"
            + " WHERE tm.trait_id = t.id) AS metadata ";

    /** The joins that turn a {@code trait} row {@code t} into the record's language. */
    String JOINS = " JOIN eol_traits.term pt ON pt.id = t.predicate_id"
            + " LEFT JOIN eol_traits.term vt ON vt.id = t.value_term_id"
            + " LEFT JOIN eol_traits.term ut ON ut.id = t.units_id"
            + " LEFT JOIN eol_traits.term nut ON nut.id = t.normal_units_id"
            + " LEFT JOIN eol_traits.term sx ON sx.id = t.sex_id"
            + " LEFT JOIN eol_traits.term ls ON ls.id = t.life_stage_id"
            + " LEFT JOIN eol_traits.term sm ON sm.id = t.statistical_method_id"
            + " LEFT JOIN eol_traits.literal l ON l.id = t.literal_id"
            + " LEFT JOIN eol_traits.subject_name sn ON sn.id = t.subject_name_id"
            + " LEFT JOIN eol_traits.source s ON s.id = t.source_id"
            + " LEFT JOIN eol_traits.citation c ON c.id = t.citation_id"
            + " LEFT JOIN eol_traits.method me ON me.id = t.method_id"
            + " LEFT JOIN eol_traits.remark r ON r.id = t.remark_id ";

    String FROM = " FROM eol_traits.trait t" + JOINS;

    /** One predicate, by URI, on one page: the predicate is resolved once, so the page index serves the read. */
    String BY_PAGE_AND_PREDICATE = " WHERE t.page_id = #{pageId}"
            + " AND t.predicate_id = (SELECT id FROM eol_traits.term WHERE uri = #{predicate}) ";

    // ── reads ────────────────────────────────────────────────────────────────
    @Select("SELECT" + COLUMNS + FROM + "WHERE t.trait_pk = #{slug}")
    EolTraitDbo selectBySlug(String slug);

    @Select("<script>SELECT" + COLUMNS + FROM
            + "WHERE t.trait_pk IN <foreach item='s' collection='slugs' open='(' separator=',' close=')'>#{s}</foreach>"
            + " ORDER BY t.trait_pk</script>")
    List<EolTraitDbo> selectBySlugSet(@Param("slugs") Collection<String> slugs);

    @Select("SELECT" + COLUMNS + FROM + "ORDER BY t.trait_pk LIMIT #{limit} OFFSET #{offset}")
    List<EolTraitDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM eol_traits.trait ORDER BY trait_pk OFFSET #{skip} LIMIT #{window}
            ) w
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Select("SELECT pt.uri, count(*) AS records FROM eol_traits.trait t"
            + " JOIN eol_traits.term pt ON pt.id = t.predicate_id"
            + " WHERE t.page_id = #{pageId} GROUP BY pt.uri ORDER BY pt.uri")
    List<EolPredicateCount> selectPredicateCounts(@Param("pageId") Long pageId);

    @Select("<script>SELECT t.page_id, pt.uri, count(*) AS records FROM eol_traits.trait t"
            + " JOIN eol_traits.term pt ON pt.id = t.predicate_id"
            + " WHERE t.page_id IN <foreach item='p' collection='pageIds' open='(' separator=',' close=')'>#{p}</foreach>"
            + " GROUP BY t.page_id, pt.uri ORDER BY t.page_id, pt.uri</script>")
    List<EolPredicateCount> selectPredicateCountsByPages(@Param("pageIds") Collection<Long> pageIds);

    /** The records of each page numbered within each predicate by {@code trait_pk}, keeping the first few of each. */
    @Select("<script>SELECT" + COLUMNS + " FROM (SELECT *, row_number() OVER (PARTITION BY page_id, predicate_id"
            + " ORDER BY trait_pk) AS rn FROM eol_traits.trait WHERE page_id IN"
            + " <foreach item='p' collection='pageIds' open='(' separator=',' close=')'>#{p}</foreach>) t" + JOINS
            + "WHERE t.rn &lt;= #{perPredicate} ORDER BY t.page_id, pt.uri, t.trait_pk</script>")
    List<EolTraitDbo> selectFirstPerPredicateByPages(@Param("pageIds") Collection<Long> pageIds,
                                                     @Param("perPredicate") int perPredicate);

    /** The page's records numbered within each predicate by {@code trait_pk}, keeping the first few. */
    @Select("SELECT" + COLUMNS + " FROM (SELECT *, row_number() OVER (PARTITION BY predicate_id ORDER BY trait_pk)"
            + " AS rn FROM eol_traits.trait WHERE page_id = #{pageId}) t" + JOINS
            + "WHERE t.rn <= #{perPredicate} ORDER BY pt.uri, t.trait_pk")
    List<EolTraitDbo> selectFirstPerPredicate(@Param("pageId") Long pageId, @Param("perPredicate") int perPredicate);

    @Select("SELECT" + COLUMNS + FROM + BY_PAGE_AND_PREDICATE
            + "ORDER BY t.trait_pk LIMIT #{limit} OFFSET #{offset}")
    List<EolTraitDbo> selectByPageAndPredicate(@Param("pageId") Long pageId, @Param("predicate") String predicate,
                                               @Param("limit") int limit, @Param("offset") int offset);

    @Select("SELECT count(*) FROM (SELECT 1 FROM eol_traits.trait t" + BY_PAGE_AND_PREDICATE
            + "ORDER BY t.trait_pk OFFSET #{skip} LIMIT #{window}) w")
    int countByPageAndPredicateInWindow(@Param("pageId") Long pageId, @Param("predicate") String predicate,
                                        @Param("skip") int skip, @Param("window") int window);

    /**
     * The page-valued records the page is on either side of, counted per side, predicate and the page on the other side,
     * most records first within each side and predicate. Each side is an arm of its own, so each reads its own index
     * ({@code trait_page_predicate}, {@code trait_object_page}); a record of the page about itself comes from both.
     * SUBJECT is put before OBJECT by the descending order of the words. Text is compared under the {@code C}
     * collation, character by character, as Java compares it; {@code starts_with} takes the named sources literally.
     */
    @Select("""
            <script>
            WITH asked AS (
                SELECT id, uri FROM eol_traits.term
                WHERE uri IN <foreach item='u' collection='predicates' open='(' separator=',' close=')'>#{u}</foreach>
            ), sided AS (
                SELECT 'SUBJECT' AS side, t.object_page_id AS partner_page_id, a.uri, t.trait_pk, t.source_id
                FROM asked a JOIN eol_traits.trait t ON t.predicate_id = a.id
                WHERE t.page_id = #{pageId} AND t.object_page_id IS NOT NULL
                UNION ALL
                SELECT 'OBJECT', t.page_id, a.uri, t.trait_pk, t.source_id
                FROM asked a JOIN eol_traits.trait t ON t.predicate_id = a.id
                WHERE t.object_page_id = #{pageId}
            )
            SELECT side, partner_page_id, uri, records, first_trait, from_sources, first_from_sources FROM (
                SELECT r.side, r.partner_page_id, r.uri, count(*) AS records, min(r.trait_pk) AS first_trait,
                    count(*) FILTER (WHERE r.from_source) AS from_sources,
                    min(r.trait_pk) FILTER (WHERE r.from_source) AS first_from_sources,
                    row_number() OVER (PARTITION BY r.side, r.uri ORDER BY count(*) DESC, r.partner_page_id) AS rn
                FROM (
                    SELECT d.side, d.partner_page_id, d.uri, d.trait_pk COLLATE "C" AS trait_pk,
                        <foreach item='s' collection='sources' open='(' separator=' OR ' close=')'>starts_with(s.text, #{s})</foreach>
                        <if test='sources.isEmpty()'>FALSE</if> AS from_source
                    FROM sided d LEFT JOIN eol_traits.source s ON s.id = d.source_id
                ) r
                GROUP BY r.side, r.uri, r.partner_page_id
            ) p
            WHERE p.rn &lt;= #{perPredicate}
            ORDER BY p.side DESC, p.uri COLLATE "C", p.rn
            </script>
            """)
    List<EolPartnerCount> selectPartners(@Param("pageId") Long pageId,
                                         @Param("predicates") Collection<String> predicates,
                                         @Param("sources") Collection<String> sources,
                                         @Param("perPredicate") int perPredicate);

    @Select("SELECT id FROM eol_traits.trait WHERE trait_pk = #{slug}")
    Long selectIdBySlug(String slug);

    @Select("<script>SELECT id, uri FROM eol_traits.term WHERE uri IN"
            + " <foreach item='u' collection='uris' open='(' separator=',' close=')'>#{u}</foreach></script>")
    List<EolTermRef> selectTermIds(@Param("uris") Collection<String> uris);

    @Select("SELECT count(*) > 0 FROM eol_traits.resource WHERE id = #{resourceId}")
    boolean resourceExists(@Param("resourceId") Integer resourceId);

    @Select("<script>SELECT metadata_pk FROM eol_traits.metadata WHERE metadata_pk IN"
            + " <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach></script>")
    List<String> selectMetadataNames(@Param("names") Collection<String> names);

    // ── writes ───────────────────────────────────────────────────────────────
    /** Inserts the record if its resource exists; a missing resource inserts no row. */
    @Insert("""
            INSERT INTO eol_traits.trait (trait_pk, page_id, resource_id, predicate_id, value_kind, value_term_id,
                object_page_id, literal_id, measurement, units_id, normal_measurement, normal_units_id,
                subject_name_id, source_id, citation_id, remark_id, method_id, sample_size, sex_id, life_stage_id,
                statistical_method_id)
            SELECT #{traitPk}, #{pageId}, r.id, #{predicateId}, #{valueKind}, CAST(#{valueTermId} AS INT),
                CAST(#{objectPageId} AS BIGINT), CAST(#{literalId} AS INT), CAST(#{measurement} AS TEXT),
                CAST(#{unitsId} AS INT), CAST(#{normalMeasurement} AS NUMERIC), CAST(#{normalUnitsId} AS INT),
                CAST(#{subjectNameId} AS INT), CAST(#{sourceId} AS INT), CAST(#{citationId} AS INT),
                CAST(#{remarkId} AS INT), CAST(#{methodId} AS SMALLINT), CAST(#{sampleSize} AS TEXT),
                CAST(#{sexId} AS INT), CAST(#{lifeStageId} AS INT), CAST(#{statisticalMethodId} AS INT)
            FROM eol_traits.resource r WHERE r.id = #{resourceId}
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(EolTraitDbo dbo);

    /** Rewrites the record if its resource exists; a missing resource updates no row. */
    @Update("""
            UPDATE eol_traits.trait SET
                page_id = #{pageId},
                resource_id = r.id,
                predicate_id = #{predicateId},
                value_kind = #{valueKind},
                value_term_id = CAST(#{valueTermId} AS INT),
                object_page_id = CAST(#{objectPageId} AS BIGINT),
                literal_id = CAST(#{literalId} AS INT),
                measurement = CAST(#{measurement} AS TEXT),
                units_id = CAST(#{unitsId} AS INT),
                normal_measurement = CAST(#{normalMeasurement} AS NUMERIC),
                normal_units_id = CAST(#{normalUnitsId} AS INT),
                subject_name_id = CAST(#{subjectNameId} AS INT),
                source_id = CAST(#{sourceId} AS INT),
                citation_id = CAST(#{citationId} AS INT),
                remark_id = CAST(#{remarkId} AS INT),
                method_id = CAST(#{methodId} AS SMALLINT),
                sample_size = CAST(#{sampleSize} AS TEXT),
                sex_id = CAST(#{sexId} AS INT),
                life_stage_id = CAST(#{lifeStageId} AS INT),
                statistical_method_id = CAST(#{statisticalMethodId} AS INT)
            FROM eol_traits.resource r
            WHERE eol_traits.trait.id = #{id} AND r.id = #{resourceId}
            """)
    int updateById(EolTraitDbo dbo);

    /** Links the record to its people in one role; the URIs are already resolved, so each links one term. */
    @Insert("<script>INSERT INTO eol_traits.trait_person (trait_id, role, term_id)"
            + " SELECT #{traitId}, #{role}, p.id FROM eol_traits.term p WHERE p.uri IN"
            + " <foreach item='u' collection='uris' open='(' separator=',' close=')'>#{u}</foreach></script>")
    int insertPeople(@Param("traitId") Long traitId, @Param("role") String role,
                     @Param("uris") Collection<String> uris);

    /** Links the record to its metadata in order; a name the table does not hold links nothing. */
    @Insert("<script>INSERT INTO eol_traits.trait_metadata (trait_id, metadata_id, ordinal)"
            + " SELECT #{traitId}, m.id, CAST(v.ordinal AS SMALLINT) FROM (VALUES"
            + " <foreach item='n' index='i' collection='names' separator=','>(#{n}, #{i})</foreach>"
            + ") AS v (slug, ordinal) JOIN eol_traits.metadata m ON m.metadata_pk = v.slug</script>")
    int insertMetadata(@Param("traitId") Long traitId, @Param("names") List<String> names);

    @Delete("DELETE FROM eol_traits.trait_person WHERE trait_id = #{traitId}")
    int deletePeople(@Param("traitId") Long traitId);

    @Delete("DELETE FROM eol_traits.trait_metadata WHERE trait_id = #{traitId}")
    int deleteMetadata(@Param("traitId") Long traitId);
}
