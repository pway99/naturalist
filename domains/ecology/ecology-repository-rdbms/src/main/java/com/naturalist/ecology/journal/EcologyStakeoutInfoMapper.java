package com.naturalist.ecology.journal;

import com.naturalist.catalog.OrganismRefCriteria;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

/**
 * MyBatis mapper for {@code stakeout}, the stakeouts' roots; their finds are {@link EcologyStakeoutFindMapper}'s.
 * References are stored flat, so reads need no JOIN; the uuid {@code id} travels as text with a {@code ::uuid} cast.
 */
@Mapper
interface EcologyStakeoutInfoMapper {

    String COLUMNS = """
            id, observed_by, target_domain, target_rank, target_name, target_count, target_stage, started_on,
            duration_seconds, zone_id, sub_zone_name, area_lat, area_lon, notes
            """;

    @Select("SELECT " + COLUMNS + " FROM stakeout WHERE id = #{id}::uuid")
    EcologyStakeoutInfoDbo selectById(String id);

    @Select("""
            <script>
            SELECT id, observed_by, target_domain, target_rank, target_name, target_count, target_stage, started_on,
                   duration_seconds, zone_id, sub_zone_name, area_lat, area_lon, notes
            FROM stakeout WHERE id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    List<EcologyStakeoutInfoDbo> selectByIdSet(@Param("ids") Collection<String> ids);

    @Select("""
            <script>
            SELECT id, observed_by, target_domain, target_rank, target_name, target_count, target_stage, started_on,
                   duration_seconds, zone_id, sub_zone_name, area_lat, area_lon, notes
            FROM stakeout WHERE observed_by = #{observedBy} AND id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            ORDER BY started_on DESC, id
            </script>
            """)
    List<EcologyStakeoutInfoDbo> selectByNaturalistAndIds(@Param("observedBy") String observedBy,
                                                          @Param("ids") Collection<String> ids);

    @Select("SELECT " + COLUMNS + " FROM stakeout ORDER BY id LIMIT #{limit} OFFSET #{offset}")
    List<EcologyStakeoutInfoDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM stakeout ORDER BY id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Select("""
            SELECT id, observed_by, target_domain, target_rank, target_name, target_count, target_stage, started_on,
                   duration_seconds, zone_id, sub_zone_name, area_lat, area_lon, notes
            FROM stakeout WHERE observed_by = #{observedBy}
            ORDER BY started_on DESC, id LIMIT #{limit} OFFSET #{offset}
            """)
    List<EcologyStakeoutInfoDbo> selectByNaturalistPage(@Param("observedBy") String observedBy,
                                                        @Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            <script>
            SELECT id, observed_by, target_domain, target_rank, target_name, target_count, target_stage, started_on,
                   duration_seconds, zone_id, sub_zone_name, area_lat, area_lon, notes
            FROM stakeout WHERE observed_by = #{owner}
            <if test='at != null'>
                AND (started_on &lt; #{at} OR (started_on = #{at} AND id &gt; #{tie}::uuid))
            </if>
            ORDER BY started_on DESC, id LIMIT #{limit}
            </script>
            """)
    List<EcologyStakeoutInfoDbo> selectByNaturalistOlderThan(@Param("owner") String owner, @Param("at") Instant at,
                                                             @Param("tie") String tie, @Param("limit") int limit);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM stakeout WHERE observed_by = #{observedBy}
                ORDER BY started_on DESC, id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countByNaturalistInWindow(@Param("observedBy") String observedBy,
                                  @Param("skip") int skip, @Param("window") int window);

    @Select("""
            <script>
            SELECT id, observed_by, target_domain, target_rank, target_name, target_count, target_stage, started_on,
                   duration_seconds, zone_id, sub_zone_name, area_lat, area_lon, notes
            FROM stakeout
            WHERE observed_by = #{observedBy} AND (
                (target_domain, target_rank, target_name) IN
                <foreach item='r' collection='refs' open='(' separator=',' close=')'>(#{r.domain}, #{r.rank}, #{r.name})</foreach>
                OR id IN (
                    SELECT stakeout_id FROM stakeout_find WHERE (subject_domain, subject_rank, subject_name) IN
                    <foreach item='r' collection='refs' open='(' separator=',' close=')'>(#{r.domain}, #{r.rank}, #{r.name})</foreach>
                )
            )
            ORDER BY started_on DESC, id
            </script>
            """)
    List<EcologyStakeoutInfoDbo> selectByNaturalistAndParticipants(
            @Param("observedBy") String observedBy, @Param("refs") Collection<OrganismRefCriteria> refs);

    @Insert("""
            INSERT INTO stakeout (id, observed_by, target_domain, target_rank, target_name, target_count, target_stage,
                started_on, duration_seconds, zone_id, sub_zone_name, area_lat, area_lon, notes)
            VALUES (#{id}::uuid, #{observedBy}, #{targetDomain}, #{targetRank}, #{targetName}, #{targetCount},
                #{targetStage}, #{startedOn}, #{durationSeconds}, #{zoneId}::uuid, #{subZoneName}, #{areaLat}, #{areaLon},
                #{notes})
            """)
    void insert(EcologyStakeoutInfoDbo dbo);

    @Update("""
            UPDATE stakeout SET
                observed_by = #{observedBy}, target_domain = #{targetDomain}, target_rank = #{targetRank},
                target_name = #{targetName}, target_count = #{targetCount}, target_stage = #{targetStage},
                started_on = #{startedOn}, duration_seconds = #{durationSeconds}, zone_id = #{zoneId}::uuid,
                sub_zone_name = #{subZoneName}, area_lat = #{areaLat}, area_lon = #{areaLon}, notes = #{notes}
            WHERE id = #{id}::uuid
            """)
    int updateById(EcologyStakeoutInfoDbo dbo);

    @Select("SELECT count(*) FROM stakeout_find WHERE stakeout_id = #{id}::uuid")
    int countFinds(String id);

    @Delete("DELETE FROM stakeout WHERE id = #{id}::uuid")
    void deleteById(String id);
}
