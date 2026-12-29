package com.naturalist.vertebrates;

import com.naturalist.taxonomy.RankCriteria;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/** MyBatis mapper for {@code vertebrate_activity} and its {@code vertebrate_activity_time} rows. Ids travel as text with a {@code ::uuid} cast. */
@Mapper
interface VertebrateActivityMapper {

    @Select("SELECT id, subject_rank, subject FROM vertebrate_activity WHERE id = #{id}::uuid")
    VertebrateActivityDbo selectById(String id);

    @Select("""
            <script>
            SELECT id, subject_rank, subject FROM vertebrate_activity WHERE id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    List<VertebrateActivityDbo> selectByIdSet(@Param("ids") Collection<String> ids);

    @Select("SELECT id, subject_rank, subject FROM vertebrate_activity ORDER BY id LIMIT #{limit} OFFSET #{offset}")
    List<VertebrateActivityDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM vertebrate_activity ORDER BY id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Select("""
            <script>
            SELECT id, subject_rank, subject FROM vertebrate_activity WHERE (subject_rank, subject) IN
            <foreach item='r' collection='ranks' open='(' separator=',' close=')'>(#{r.rank}, #{r.name})</foreach>
            ORDER BY id
            </script>
            """)
    List<VertebrateActivityDbo> selectBySubjects(@Param("ranks") Collection<RankCriteria> ranks);

    @Insert("""
            INSERT INTO vertebrate_activity (id, subject_rank, subject)
            VALUES (#{id}::uuid, #{subjectRank}, #{subject})
            """)
    void insert(VertebrateActivityDbo row);

    @Update("UPDATE vertebrate_activity SET subject_rank = #{subjectRank}, subject = #{subject} WHERE id = #{id}::uuid")
    int updateById(VertebrateActivityDbo row);

    @Select("""
            <script>
            SELECT activity_id, time_of_day FROM vertebrate_activity_time WHERE activity_id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    List<VertebrateActivityTimeDbo> selectValues(@Param("ids") Collection<String> ids);

    @Insert("INSERT INTO vertebrate_activity_time (activity_id, time_of_day) VALUES (#{activityId}::uuid, #{timeOfDay})")
    int insertValue(VertebrateActivityTimeDbo row);

    @Delete("DELETE FROM vertebrate_activity_time WHERE activity_id = #{id}::uuid")
    void deleteValues(String id);
}
