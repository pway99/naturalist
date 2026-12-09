package com.naturalist.clades;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/**
 * MyBatis mapper for {@code clade_reference}, a surrogate-UUID entity. Reads JOIN {@code clade} to project the clade
 * {@code name}; writes nested-select {@code clade.id} from that name. The uuid {@code id} travels as text and is cast to
 * uuid in SQL ({@code ::uuid}), with no MyBatis type handler.
 */
@Mapper
interface CladeReferenceMapper {

    String SELECT_JOIN = """
            SELECT r.id, c.name AS clade, r.citation_name
            FROM clade_reference r JOIN clade c ON c.id = r.clade_id
            """;

    @Select(SELECT_JOIN + " WHERE r.id = #{id}::uuid")
    CladeReferenceDbo selectById(String id);

    @Select("""
            <script>
            SELECT r.id, c.name AS clade, r.citation_name
            FROM clade_reference r JOIN clade c ON c.id = r.clade_id
            WHERE r.id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    List<CladeReferenceDbo> selectByIdSet(@Param("ids") Collection<String> ids);

    @Select("""
            <script>
            SELECT r.id, c.name AS clade, r.citation_name
            FROM clade_reference r JOIN clade c ON c.id = r.clade_id
            WHERE c.name IN
            <foreach item='n' collection='clades' open='(' separator=',' close=')'>#{n}</foreach>
            </script>
            """)
    List<CladeReferenceDbo> selectByCladeNames(@Param("clades") Collection<String> clades);

    @Select(SELECT_JOIN + " ORDER BY r.id LIMIT #{limit} OFFSET #{offset}")
    List<CladeReferenceDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM clade_reference ORDER BY id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Insert("""
            INSERT INTO clade_reference (id, clade_id, citation_name)
            SELECT #{id}::uuid, id, #{citationName} FROM clade WHERE name = #{clade}
            """)
    int insert(CladeReferenceDbo dbo);

    @Update("""
            UPDATE clade_reference SET
                citation_name = #{citationName},
                clade_id = (SELECT id FROM clade WHERE name = #{clade})
            WHERE id = #{id}::uuid
            """)
    int updateById(CladeReferenceDbo dbo);

    @Delete("""
            <script>
            DELETE FROM clade_reference WHERE id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    int deleteByIds(@Param("ids") Collection<String> ids);
}
