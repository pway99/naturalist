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

/** MyBatis mapper for {@code vertebrate_diet} and its {@code vertebrate_diet_food} rows. Ids travel as text with a {@code ::uuid} cast. */
@Mapper
interface VertebrateDietMapper {

    @Select("SELECT id, subject_rank, subject FROM vertebrate_diet WHERE id = #{id}::uuid")
    VertebrateDietDbo selectById(String id);

    @Select("""
            <script>
            SELECT id, subject_rank, subject FROM vertebrate_diet WHERE id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    List<VertebrateDietDbo> selectByIdSet(@Param("ids") Collection<String> ids);

    @Select("SELECT id, subject_rank, subject FROM vertebrate_diet ORDER BY id LIMIT #{limit} OFFSET #{offset}")
    List<VertebrateDietDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM vertebrate_diet ORDER BY id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Select("""
            <script>
            SELECT id, subject_rank, subject FROM vertebrate_diet WHERE (subject_rank, subject) IN
            <foreach item='r' collection='ranks' open='(' separator=',' close=')'>(#{r.rank}, #{r.name})</foreach>
            ORDER BY id
            </script>
            """)
    List<VertebrateDietDbo> selectBySubjects(@Param("ranks") Collection<RankCriteria> ranks);

    @Insert("""
            INSERT INTO vertebrate_diet (id, subject_rank, subject)
            VALUES (#{id}::uuid, #{subjectRank}, #{subject})
            """)
    void insert(VertebrateDietDbo row);

    @Update("UPDATE vertebrate_diet SET subject_rank = #{subjectRank}, subject = #{subject} WHERE id = #{id}::uuid")
    int updateById(VertebrateDietDbo row);

    @Select("""
            <script>
            SELECT diet_id, food FROM vertebrate_diet_food WHERE diet_id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    List<VertebrateDietFoodDbo> selectValues(@Param("ids") Collection<String> ids);

    @Insert("INSERT INTO vertebrate_diet_food (diet_id, food) VALUES (#{dietId}::uuid, #{food})")
    int insertValue(VertebrateDietFoodDbo row);

    @Delete("DELETE FROM vertebrate_diet_food WHERE diet_id = #{id}::uuid")
    void deleteValues(String id);
}
