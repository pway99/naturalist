package com.naturalist.library;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/** MyBatis mapper for {@code reference_site}. The uuid {@code id} travels as text and is cast in SQL ({@code ::uuid}). */
@Mapper
interface ReferenceSiteMapper {

    @Select("SELECT id, host FROM reference_site WHERE id = #{id}::uuid")
    ReferenceSiteDbo selectById(String id);

    @Select("""
            <script>
            SELECT id, host FROM reference_site WHERE id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    List<ReferenceSiteDbo> selectByIdSet(@Param("ids") Collection<String> ids);

    @Select("SELECT id, host FROM reference_site ORDER BY id LIMIT #{limit} OFFSET #{offset}")
    List<ReferenceSiteDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM reference_site ORDER BY id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Select("SELECT id, host FROM reference_site ORDER BY host")
    List<ReferenceSiteDbo> selectAll();

    @Select("SELECT id, host FROM reference_site WHERE host = #{host}")
    ReferenceSiteDbo selectByHost(String host);

    @Insert("INSERT INTO reference_site (id, host) VALUES (#{id}::uuid, #{host})")
    int insert(ReferenceSiteDbo dbo);

    @Update("UPDATE reference_site SET host = #{host} WHERE id = #{id}::uuid")
    int updateById(ReferenceSiteDbo dbo);

    @Delete("DELETE FROM reference_site WHERE id = #{id}::uuid")
    int deleteById(String id);
}
