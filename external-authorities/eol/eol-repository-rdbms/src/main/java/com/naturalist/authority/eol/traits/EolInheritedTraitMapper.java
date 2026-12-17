package com.naturalist.authority.eol.traits;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/**
 * MyBatis mapper for {@code eol_traits.inferred}. Reads join {@code trait} to project the record's slug; writes
 * resolve {@code trait_id} from it, so a link to an absent record writes no row.
 */
@Mapper
interface EolInheritedTraitMapper {

    String COLUMNS = " i.page_id, t.trait_pk ";

    String FROM = " FROM eol_traits.inferred i JOIN eol_traits.trait t ON t.id = i.trait_id ";

    // ── reads ────────────────────────────────────────────────────────────────
    @Select("SELECT" + COLUMNS + FROM + "WHERE i.page_id = #{pageId} AND t.trait_pk = #{traitPk}")
    EolInheritedTraitDbo selectByKey(@Param("pageId") Long pageId, @Param("traitPk") String traitPk);

    @Select("<script>SELECT" + COLUMNS + FROM
            + "WHERE (i.page_id, t.trait_pk) IN"
            + " <foreach item='k' collection='keys' open='(' separator=',' close=')'>(#{k.pageId}, #{k.traitPk})</foreach>"
            + " ORDER BY i.page_id, t.trait_pk</script>")
    List<EolInheritedTraitDbo> selectByKeySet(@Param("keys") Collection<EolInheritedTraitKey> keys);

    @Select("SELECT" + COLUMNS + FROM + "WHERE i.page_id = #{pageId} ORDER BY t.trait_pk")
    List<EolInheritedTraitDbo> selectByPage(@Param("pageId") Long pageId);

    @Select("<script>SELECT" + COLUMNS + FROM + "WHERE i.page_id IN"
            + " <foreach item='p' collection='pageIds' open='(' separator=',' close=')'>#{p}</foreach>"
            + " ORDER BY i.page_id, t.trait_pk</script>")
    List<EolInheritedTraitDbo> selectByPages(@Param("pageIds") Collection<Long> pageIds);

    @Select("SELECT" + COLUMNS + FROM + "ORDER BY i.page_id, t.trait_pk LIMIT #{limit} OFFSET #{offset}")
    List<EolInheritedTraitDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM eol_traits.inferred i JOIN eol_traits.trait t ON t.id = i.trait_id
                ORDER BY i.page_id, t.trait_pk OFFSET #{skip} LIMIT #{window}
            ) w
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    // ── writes ───────────────────────────────────────────────────────────────
    @Insert("""
            INSERT INTO eol_traits.inferred (page_id, trait_id)
            SELECT #{pageId}, t.id FROM eol_traits.trait t WHERE t.trait_pk = #{traitPk}
            """)
    int insert(EolInheritedTraitDbo dbo);

    /** A link is its parts, so an update changes nothing; it answers whether the link exists. */
    @Update("""
            UPDATE eol_traits.inferred i SET page_id = i.page_id
            FROM eol_traits.trait t
            WHERE i.trait_id = t.id AND i.page_id = #{pageId} AND t.trait_pk = #{traitPk}
            """)
    int touch(EolInheritedTraitDbo dbo);
}
