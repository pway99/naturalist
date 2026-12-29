package com.naturalist.vertebrates.reptile;

import com.naturalist.taxonomy.RankCriteria;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/** MyBatis mapper for {@code reptile_birth}. Ids travel as text with a {@code ::uuid} cast. */
@Mapper
interface ReptileBirthMapper {

    @Select("SELECT id, subject_rank, subject, mode FROM reptile_birth WHERE id = #{id}::uuid")
    ReptileBirthDbo selectById(String id);

    @Select("""
            <script>
            SELECT id, subject_rank, subject, mode FROM reptile_birth WHERE id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    List<ReptileBirthDbo> selectByIdSet(@Param("ids") Collection<String> ids);

    @Select("SELECT id, subject_rank, subject, mode FROM reptile_birth ORDER BY id LIMIT #{limit} OFFSET #{offset}")
    List<ReptileBirthDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM reptile_birth ORDER BY id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Select("""
            <script>
            SELECT id, subject_rank, subject, mode FROM reptile_birth WHERE (subject_rank, subject) IN
            <foreach item='r' collection='ranks' open='(' separator=',' close=')'>(#{r.rank}, #{r.name})</foreach>
            ORDER BY id
            </script>
            """)
    List<ReptileBirthDbo> selectBySubjects(@Param("ranks") Collection<RankCriteria> ranks);

    @Insert("""
            INSERT INTO reptile_birth (id, subject_rank, subject, mode)
            VALUES (#{id}::uuid, #{subjectRank}, #{subject}, #{mode})
            """)
    void insert(ReptileBirthDbo row);

    @Update("UPDATE reptile_birth SET subject_rank = #{subjectRank}, subject = #{subject}, mode = #{mode} WHERE id = #{id}::uuid")
    int updateById(ReptileBirthDbo row);
}
