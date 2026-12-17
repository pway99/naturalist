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
 * MyBatis mapper for {@code eol_hierarchy.taxon}. Tables are named with their schema, because the DDL file is
 * unqualified and the same file builds the importer's {@code eol_hierarchy_next}. Reads LEFT JOIN the parent to
 * project its {@code taxon_id} as {@code parent_taxon_id}. Writes resolve {@code parent_id} from the parent's
 * {@code taxon_id}, and a parent that is named but absent writes no row, which the adapter turns into
 * {@code EntityNotFoundException}. The nullable columns are cast in the INSERT ... SELECT, so a null parameter
 * has a type.
 */
@Mapper
interface EolTaxonMapper {

    String COLUMNS = """
            t.taxon_id, p.taxon_id AS parent_taxon_id, t.scientific_name, t.canonical_name, t.authorship, t.rank,
            t.page_id, t.landmark, t.dataset_id, t.source, t.further_information, t.match_key
            """;

    String FROM = " FROM eol_hierarchy.taxon t LEFT JOIN eol_hierarchy.taxon p ON p.id = t.parent_id ";

    /**
     * The walk up from the starting row, one recursive query. It stops at depth 200: a lineage that is still
     * climbing then is a parent cycle, which the adapter refuses. The rows come back root first.
     */
    String LINEAGE = """
            SELECT t.taxon_id, p.taxon_id AS parent_taxon_id, t.scientific_name, t.canonical_name, t.authorship, t.rank,
                   t.page_id, t.landmark, t.dataset_id, t.source, t.further_information, t.match_key
            FROM up JOIN eol_hierarchy.taxon t ON t.id = up.id
            LEFT JOIN eol_hierarchy.taxon p ON p.id = t.parent_id
            ORDER BY up.depth DESC
            """;

    String LINEAGE_RECURSION = """
              UNION ALL
                SELECT t.id, t.parent_id, up.depth + 1
                FROM eol_hierarchy.taxon t JOIN up ON t.id = up.parent_id
                WHERE up.depth < 200
            )
            """;

    // ── reads ────────────────────────────────────────────────────────────────
    @Select("SELECT " + COLUMNS + FROM + " WHERE t.taxon_id = #{name}")
    EolTaxonDbo selectByName(String name);

    @Select("<script>SELECT " + COLUMNS + FROM
            + "WHERE t.taxon_id IN <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>"
            + " ORDER BY t.taxon_id</script>")
    List<EolTaxonDbo> selectByNameSet(@Param("names") Collection<String> names);

    @Select("SELECT " + COLUMNS + FROM + " WHERE t.page_id = #{pageId}")
    EolTaxonDbo selectByPageId(@Param("pageId") Long pageId);

    @Select("<script>SELECT " + COLUMNS + FROM
            + "WHERE t.page_id IN <foreach item='n' collection='pageIds' open='(' separator=',' close=')'>#{n}</foreach>"
            + " ORDER BY t.taxon_id</script>")
    List<EolTaxonDbo> selectByPageIds(@Param("pageIds") Collection<Long> pageIds);

    @Select("SELECT " + COLUMNS + FROM + " ORDER BY t.taxon_id LIMIT #{limit} OFFSET #{offset}")
    List<EolTaxonDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM eol_hierarchy.taxon ORDER BY taxon_id OFFSET #{skip} LIMIT #{window}
            ) w
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Select("""
            WITH RECURSIVE up(id, parent_id, depth) AS (
                SELECT id, parent_id, 0 FROM eol_hierarchy.taxon WHERE taxon_id = #{name}
            """ + LINEAGE_RECURSION + LINEAGE)
    List<EolTaxonDbo> selectLineageByName(@Param("name") String name);

    @Select("""
            WITH RECURSIVE up(id, parent_id, depth) AS (
                SELECT id, parent_id, 0 FROM eol_hierarchy.taxon WHERE page_id = #{pageId}
            """ + LINEAGE_RECURSION + LINEAGE)
    List<EolTaxonDbo> selectLineageByPageId(@Param("pageId") Long pageId);

    /**
     * The walk up from every requested page id in one recursive query, the starting page id carried through the
     * recursion as {@code start_page_id}. It stops at depth 200, like the single lineages. Rows come back grouped
     * by starting page id, each group root first.
     */
    @Select("""
            <script>
            WITH RECURSIVE up(start_page_id, id, parent_id, depth) AS (
                SELECT page_id, id, parent_id, 0 FROM eol_hierarchy.taxon
                WHERE page_id IN <foreach item='n' collection='pageIds' open='(' separator=',' close=')'>#{n}</foreach>
              UNION ALL
                SELECT up.start_page_id, t.id, t.parent_id, up.depth + 1
                FROM eol_hierarchy.taxon t JOIN up ON t.id = up.parent_id
                WHERE up.depth &lt; 200
            )
            SELECT up.start_page_id, t.taxon_id, p.taxon_id AS parent_taxon_id, t.scientific_name, t.canonical_name,
                   t.authorship, t.rank, t.page_id, t.landmark, t.dataset_id, t.source, t.further_information,
                   t.match_key
            FROM up JOIN eol_hierarchy.taxon t ON t.id = up.id
            LEFT JOIN eol_hierarchy.taxon p ON p.id = t.parent_id
            ORDER BY up.start_page_id, up.depth DESC
            </script>
            """)
    List<EolTaxonDbo> selectLineagesByPageIds(@Param("pageIds") Collection<Long> pageIds);

    @Select("SELECT " + COLUMNS + FROM + " WHERE p.taxon_id = #{parent}"
            + " ORDER BY t.canonical_name COLLATE \"C\", t.taxon_id LIMIT #{limit} OFFSET #{offset}")
    List<EolTaxonDbo> selectChildren(@Param("parent") String parent, @Param("limit") int limit,
                                     @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM eol_hierarchy.taxon c JOIN eol_hierarchy.taxon p ON p.id = c.parent_id
                WHERE p.taxon_id = #{parent}
                ORDER BY c.canonical_name COLLATE "C", c.taxon_id OFFSET #{skip} LIMIT #{window}
            ) w
            """)
    int countChildrenInWindow(@Param("parent") String parent, @Param("skip") int skip,
                              @Param("window") int window);

    @Select("""
            SELECT count(*) FROM eol_hierarchy.taxon c JOIN eol_hierarchy.taxon p ON p.id = c.parent_id
            WHERE p.taxon_id = #{parent}
            """)
    int countChildren(@Param("parent") String parent);

    /** The child count of each taxon with one of the page ids, in one read; a leaf counts zero. */
    @Select("<script>SELECT p.page_id AS page_id, count(c.id) AS children FROM eol_hierarchy.taxon p"
            + " LEFT JOIN eol_hierarchy.taxon c ON c.parent_id = p.id"
            + " WHERE p.page_id IN <foreach item='n' collection='parents' open='(' separator=',' close=')'>#{n}</foreach>"
            + " GROUP BY p.page_id</script>")
    List<EolChildCount> selectChildCounts(@Param("parents") Collection<Long> parents);

    @Select("SELECT " + COLUMNS + FROM + " WHERE t.match_key = #{matchKey}"
            + " AND (CAST(#{rank} AS VARCHAR) IS NULL OR t.rank = #{rank}) ORDER BY t.taxon_id")
    List<EolTaxonDbo> selectBySearchName(@Param("matchKey") String matchKey, @Param("rank") String rank);

    @Select("<script>SELECT " + COLUMNS + FROM
            + "WHERE t.match_key IN <foreach item='k' collection='matchKeys' open='(' separator=',' close=')'>#{k}</foreach>"
            + " ORDER BY t.taxon_id</script>")
    List<EolTaxonDbo> selectBySearchNames(@Param("matchKeys") Collection<String> matchKeys);

    /**
     * As {@link #selectLineagesByPageIds}, started from taxon names: the starting name is carried through the
     * recursion as {@code start_taxon_id}, so taxa without a page id are reached too.
     */
    @Select("""
            <script>
            WITH RECURSIVE up(start_taxon_id, id, parent_id, depth) AS (
                SELECT taxon_id, id, parent_id, 0 FROM eol_hierarchy.taxon
                WHERE taxon_id IN <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>
              UNION ALL
                SELECT up.start_taxon_id, t.id, t.parent_id, up.depth + 1
                FROM eol_hierarchy.taxon t JOIN up ON t.id = up.parent_id
                WHERE up.depth &lt; 200
            )
            SELECT up.start_taxon_id, t.taxon_id, p.taxon_id AS parent_taxon_id, t.scientific_name, t.canonical_name,
                   t.authorship, t.rank, t.page_id, t.landmark, t.dataset_id, t.source, t.further_information,
                   t.match_key
            FROM up JOIN eol_hierarchy.taxon t ON t.id = up.id
            LEFT JOIN eol_hierarchy.taxon p ON p.id = t.parent_id
            ORDER BY up.start_taxon_id, up.depth DESC
            </script>
            """)
    List<EolTaxonDbo> selectLineagesByNames(@Param("names") Collection<String> names);

    // ── writes ───────────────────────────────────────────────────────────────
    @Insert("""
            INSERT INTO eol_hierarchy.taxon (taxon_id, parent_id, scientific_name, canonical_name, authorship, rank,
                page_id, landmark, dataset_id, source, further_information, match_key)
            SELECT #{taxonId}, p.id, #{scientificName}, #{canonicalName}, CAST(#{authorship} AS TEXT),
                CAST(#{rank} AS VARCHAR), CAST(#{pageId} AS BIGINT), CAST(#{landmark} AS SMALLINT),
                #{datasetId}, #{source}, CAST(#{furtherInformation} AS TEXT), #{matchKey}
            FROM (SELECT 1) one LEFT JOIN eol_hierarchy.taxon p ON p.taxon_id = CAST(#{parentTaxonId} AS VARCHAR)
            WHERE CAST(#{parentTaxonId} AS VARCHAR) IS NULL OR p.id IS NOT NULL
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(EolTaxonDbo dbo);

    @Update("""
            UPDATE eol_hierarchy.taxon t SET
                parent_id = p.id,
                scientific_name = #{scientificName},
                canonical_name = #{canonicalName},
                authorship = CAST(#{authorship} AS TEXT),
                rank = CAST(#{rank} AS VARCHAR),
                page_id = CAST(#{pageId} AS BIGINT),
                landmark = CAST(#{landmark} AS SMALLINT),
                dataset_id = #{datasetId},
                source = #{source},
                further_information = CAST(#{furtherInformation} AS TEXT),
                match_key = #{matchKey}
            FROM (SELECT 1) one LEFT JOIN eol_hierarchy.taxon p ON p.taxon_id = CAST(#{parentTaxonId} AS VARCHAR)
            WHERE t.taxon_id = #{taxonId}
              AND (CAST(#{parentTaxonId} AS VARCHAR) IS NULL OR p.id IS NOT NULL)
            """)
    int updateByTaxonId(EolTaxonDbo dbo);
}
