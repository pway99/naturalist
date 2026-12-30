package com.naturalist.ecology.journal;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/**
 * MyBatis mapper for {@code stakeout_find}; the uuid ids travel as text with a {@code ::uuid} cast. The finds of a set
 * of stakeouts load in one query keyed on the stakeout-id set (no N+1), in id order: UUIDv7 ids are time-ordered, so
 * that is the order they were recorded.
 */
@Mapper
interface EcologyStakeoutFindMapper {

    String COLUMNS =
            "id, stakeout_id, subject_domain, subject_rank, subject_name, kind, count, words, looked_where";

    @Select("SELECT " + COLUMNS + " FROM stakeout_find WHERE id = #{id}::uuid")
    EcologyStakeoutFindDbo selectById(String id);

    @Select("""
            <script>
            SELECT id, stakeout_id, subject_domain, subject_rank, subject_name, kind, count, words, looked_where
            FROM stakeout_find WHERE id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    List<EcologyStakeoutFindDbo> selectByIdSet(@Param("ids") Collection<String> ids);

    @Select("SELECT " + COLUMNS + " FROM stakeout_find ORDER BY id LIMIT #{limit} OFFSET #{offset}")
    List<EcologyStakeoutFindDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM stakeout_find ORDER BY id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Select("""
            <script>
            SELECT id, stakeout_id, subject_domain, subject_rank, subject_name, kind, count, words, looked_where
            FROM stakeout_find WHERE stakeout_id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            ORDER BY id
            </script>
            """)
    List<EcologyStakeoutFindDbo> selectByStakeouts(@Param("ids") Collection<String> ids);

    @Select("SELECT count(*) FROM stakeout WHERE id = #{id}::uuid")
    int countStakeout(String id);

    @Insert("""
            INSERT INTO stakeout_find (id, stakeout_id, subject_domain, subject_rank, subject_name, kind, count, words,
                looked_where)
            VALUES (#{id}::uuid, #{stakeoutId}::uuid, #{subjectDomain}, #{subjectRank}, #{subjectName}, #{kind}, #{count},
                #{words}, #{lookedWhere})
            """)
    void insert(EcologyStakeoutFindDbo dbo);

    @Update("""
            UPDATE stakeout_find SET stakeout_id = #{stakeoutId}::uuid, subject_domain = #{subjectDomain},
                subject_rank = #{subjectRank}, subject_name = #{subjectName}, kind = #{kind}, count = #{count},
                words = #{words}, looked_where = #{lookedWhere}
            WHERE id = #{id}::uuid
            """)
    int updateById(EcologyStakeoutFindDbo dbo);

    @Delete("DELETE FROM stakeout_find WHERE id = #{id}::uuid")
    void deleteById(String id);

    @Delete("DELETE FROM stakeout_find WHERE stakeout_id = #{stakeoutId}::uuid")
    void deleteByStakeout(String stakeoutId);
}
