package com.naturalist.vertebrates.bird;

import com.naturalist.taxonomy.RankCriteria;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/** MyBatis mapper for {@code bird_nesting}. Ids travel as text with a {@code ::uuid} cast. */
@Mapper
interface BirdNestingMapper {

    @Select("SELECT id, subject_rank, subject, nest, chicks FROM bird_nesting WHERE id = #{id}::uuid")
    BirdNestingDbo selectById(String id);

    @Select("""
            <script>
            SELECT id, subject_rank, subject, nest, chicks FROM bird_nesting WHERE id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    List<BirdNestingDbo> selectByIdSet(@Param("ids") Collection<String> ids);

    @Select("SELECT id, subject_rank, subject, nest, chicks FROM bird_nesting ORDER BY id LIMIT #{limit} OFFSET #{offset}")
    List<BirdNestingDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM bird_nesting ORDER BY id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Select("""
            <script>
            SELECT id, subject_rank, subject, nest, chicks FROM bird_nesting WHERE (subject_rank, subject) IN
            <foreach item='r' collection='ranks' open='(' separator=',' close=')'>(#{r.rank}, #{r.name})</foreach>
            ORDER BY id
            </script>
            """)
    List<BirdNestingDbo> selectBySubjects(@Param("ranks") Collection<RankCriteria> ranks);

    @Insert("""
            INSERT INTO bird_nesting (id, subject_rank, subject, nest, chicks)
            VALUES (#{id}::uuid, #{subjectRank}, #{subject}, #{nest}, #{chicks})
            """)
    void insert(BirdNestingDbo row);

    @Update("UPDATE bird_nesting SET subject_rank = #{subjectRank}, subject = #{subject}, nest = #{nest}, chicks = #{chicks} WHERE id = #{id}::uuid")
    int updateById(BirdNestingDbo row);
}
