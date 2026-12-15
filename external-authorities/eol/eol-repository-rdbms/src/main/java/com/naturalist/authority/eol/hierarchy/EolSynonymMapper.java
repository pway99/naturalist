package com.naturalist.authority.eol.hierarchy;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/**
 * MyBatis mapper for {@code eol_hierarchy.synonym}. Reads JOIN the accepted taxon to project its
 * {@code taxon_id} as {@code accepted_taxon_id}; writes resolve {@code accepted_id} from it, so an absent accepted
 * taxon writes no row.
 */
@Mapper
interface EolSynonymMapper {

    String COLUMNS = """
            s.synonym_id, t.taxon_id AS accepted_taxon_id, s.scientific_name, s.canonical_name, s.authorship, s.rank,
            s.dataset_id, s.source, s.further_information, s.match_key
            """;

    String FROM = " FROM eol_hierarchy.synonym s JOIN eol_hierarchy.taxon t ON t.id = s.accepted_id ";

    // ── reads ────────────────────────────────────────────────────────────────
    @Select("SELECT " + COLUMNS + FROM + " WHERE s.synonym_id = #{name}")
    EolSynonymDbo selectByName(String name);

    @Select("<script>SELECT " + COLUMNS + FROM
            + "WHERE s.synonym_id IN <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>"
            + " ORDER BY s.synonym_id</script>")
    List<EolSynonymDbo> selectByNameSet(@Param("names") Collection<String> names);

    @Select("SELECT " + COLUMNS + FROM + " ORDER BY s.synonym_id LIMIT #{limit} OFFSET #{offset}")
    List<EolSynonymDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM eol_hierarchy.synonym ORDER BY synonym_id OFFSET #{skip} LIMIT #{window}
            ) w
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Select("SELECT " + COLUMNS + FROM + " WHERE s.match_key = #{matchKey}"
            + " AND (CAST(#{rank} AS VARCHAR) IS NULL OR s.rank = #{rank}) ORDER BY s.synonym_id")
    List<EolSynonymDbo> selectBySearchName(@Param("matchKey") String matchKey, @Param("rank") String rank);

    @Select("<script>SELECT " + COLUMNS + FROM
            + "WHERE s.match_key IN <foreach item='k' collection='matchKeys' open='(' separator=',' close=')'>#{k}</foreach>"
            + " ORDER BY s.synonym_id</script>")
    List<EolSynonymDbo> selectBySearchNames(@Param("matchKeys") Collection<String> matchKeys);

    @Select("SELECT " + COLUMNS + FROM + " WHERE t.taxon_id = #{accepted}"
            + " ORDER BY s.canonical_name COLLATE \"C\", s.synonym_id LIMIT #{limit} OFFSET #{offset}")
    List<EolSynonymDbo> selectByAcceptedTaxon(@Param("accepted") String accepted, @Param("limit") int limit,
                                              @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM eol_hierarchy.synonym s JOIN eol_hierarchy.taxon t ON t.id = s.accepted_id
                WHERE t.taxon_id = #{accepted}
                ORDER BY s.canonical_name COLLATE "C", s.synonym_id OFFSET #{skip} LIMIT #{window}
            ) w
            """)
    int countByAcceptedTaxonInWindow(@Param("accepted") String accepted, @Param("skip") int skip,
                                     @Param("window") int window);

    // ── writes ───────────────────────────────────────────────────────────────
    @Insert("""
            INSERT INTO eol_hierarchy.synonym (synonym_id, accepted_id, scientific_name, canonical_name, authorship,
                rank, dataset_id, source, further_information, match_key)
            SELECT #{synonymId}, t.id, #{scientificName}, #{canonicalName}, CAST(#{authorship} AS TEXT),
                CAST(#{rank} AS VARCHAR), #{datasetId}, #{source}, CAST(#{furtherInformation} AS TEXT), #{matchKey}
            FROM eol_hierarchy.taxon t WHERE t.taxon_id = #{acceptedTaxonId}
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(EolSynonymDbo dbo);

    @Update("""
            UPDATE eol_hierarchy.synonym s SET
                accepted_id = t.id,
                scientific_name = #{scientificName},
                canonical_name = #{canonicalName},
                authorship = CAST(#{authorship} AS TEXT),
                rank = CAST(#{rank} AS VARCHAR),
                dataset_id = #{datasetId},
                source = #{source},
                further_information = CAST(#{furtherInformation} AS TEXT),
                match_key = #{matchKey}
            FROM eol_hierarchy.taxon t
            WHERE s.synonym_id = #{synonymId} AND t.taxon_id = #{acceptedTaxonId}
            """)
    int updateBySynonymId(EolSynonymDbo dbo);
}
