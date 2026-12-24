package com.naturalist.insects;

import com.naturalist.taxonomy.RankCriteria;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/**
 * MyBatis mapper for {@code insect_feature_assignment} — a surrogate-UUID entity. Both the
 * {@code id} and the within-insects {@code feature_id} FK travel as text and are cast in SQL
 * ({@code ::uuid}); no JOIN is needed because the feature reference is a direct id. A set of ranks
 * is resolved in one query by {@link #selectByRanks}, a row-value {@code IN} over the
 * {@code (rank, rank_name)} pair, parameterised with {@link RankCriteria}.
 */
@Mapper
interface InsectFeatureAssignmentMapper {

    String COLUMNS = "id, feature_id, rank, rank_name, ordinal";

    @Select("SELECT " + COLUMNS + " FROM insect_feature_assignment WHERE id = #{id}::uuid")
    InsectFeatureAssignmentDbo selectById(String id);

    @Select("""
            <script>
            SELECT id, feature_id, rank, rank_name, ordinal FROM insect_feature_assignment WHERE id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    List<InsectFeatureAssignmentDbo> selectByIdSet(@Param("ids") Collection<String> ids);

    @Select("SELECT " + COLUMNS + " FROM insect_feature_assignment ORDER BY id LIMIT #{limit} OFFSET #{offset}")
    List<InsectFeatureAssignmentDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM insect_feature_assignment ORDER BY id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Select("""
            SELECT id, feature_id, rank, rank_name, ordinal FROM insect_feature_assignment
            WHERE rank = #{rank} AND rank_name = #{rankName} ORDER BY ordinal
            """)
    List<InsectFeatureAssignmentDbo> selectByRank(@Param("rank") String rank, @Param("rankName") String rankName);

    @Select("""
            <script>
            SELECT id, feature_id, rank, rank_name, ordinal FROM insect_feature_assignment
            WHERE (rank, rank_name) IN
            <foreach item='r' collection='ranks' open='(' separator=',' close=')'>
                (#{r.rank}, #{r.name})
            </foreach>
            ORDER BY ordinal
            </script>
            """)
    List<InsectFeatureAssignmentDbo> selectByRanks(@Param("ranks") Collection<RankCriteria> ranks);

    @Select("""
            SELECT id, feature_id, rank, rank_name, ordinal FROM insect_feature_assignment
            WHERE feature_id = #{featureId}::uuid ORDER BY ordinal
            """)
    List<InsectFeatureAssignmentDbo> selectByFeatureId(String featureId);

    /** The one row of the {@code UNIQUE (feature_id, rank_name)} pair, or null. */
    @Select("""
            SELECT id, feature_id, rank, rank_name, ordinal FROM insect_feature_assignment
            WHERE feature_id = #{featureId}::uuid AND rank_name = #{rankName}
            """)
    InsectFeatureAssignmentDbo selectByFeatureAndRankName(@Param("featureId") String featureId,
                                                          @Param("rankName") String rankName);

    @Insert("""
            INSERT INTO insect_feature_assignment (id, feature_id, rank, rank_name, ordinal)
            VALUES (#{id}::uuid, #{featureId}::uuid, #{rank}, #{rankName}, #{ordinal})
            """)
    int insert(InsectFeatureAssignmentDbo dbo);

    @Update("""
            UPDATE insect_feature_assignment SET
                feature_id = #{featureId}::uuid, rank = #{rank}, rank_name = #{rankName}, ordinal = #{ordinal}
            WHERE id = #{id}::uuid
            """)
    int updateById(InsectFeatureAssignmentDbo dbo);
}
