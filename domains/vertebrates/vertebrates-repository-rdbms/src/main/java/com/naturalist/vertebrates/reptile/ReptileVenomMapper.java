package com.naturalist.vertebrates.reptile;

import com.naturalist.taxonomy.RankCriteria;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/** MyBatis mapper for {@code reptile_venom}. Ids travel as text with a {@code ::uuid} cast. */
@Mapper
interface ReptileVenomMapper {

    @Select("SELECT id, subject_rank, subject, status, advice FROM reptile_venom WHERE id = #{id}::uuid")
    ReptileVenomDbo selectById(String id);

    @Select("""
            <script>
            SELECT id, subject_rank, subject, status, advice FROM reptile_venom WHERE id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    List<ReptileVenomDbo> selectByIdSet(@Param("ids") Collection<String> ids);

    @Select("SELECT id, subject_rank, subject, status, advice FROM reptile_venom ORDER BY id LIMIT #{limit} OFFSET #{offset}")
    List<ReptileVenomDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM reptile_venom ORDER BY id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Select("""
            <script>
            SELECT id, subject_rank, subject, status, advice FROM reptile_venom WHERE (subject_rank, subject) IN
            <foreach item='r' collection='ranks' open='(' separator=',' close=')'>(#{r.rank}, #{r.name})</foreach>
            ORDER BY id
            </script>
            """)
    List<ReptileVenomDbo> selectBySubjects(@Param("ranks") Collection<RankCriteria> ranks);

    @Insert("""
            INSERT INTO reptile_venom (id, subject_rank, subject, status, advice)
            VALUES (#{id}::uuid, #{subjectRank}, #{subject}, #{status}, #{advice})
            """)
    void insert(ReptileVenomDbo row);

    @Update("UPDATE reptile_venom SET subject_rank = #{subjectRank}, subject = #{subject}, status = #{status}, advice = #{advice} WHERE id = #{id}::uuid")
    int updateById(ReptileVenomDbo row);
}
