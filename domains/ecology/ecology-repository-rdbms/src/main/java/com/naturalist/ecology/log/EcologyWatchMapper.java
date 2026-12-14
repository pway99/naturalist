package com.naturalist.ecology.log;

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
 * MyBatis mapper for {@code watch} and its {@code watch_found} child. References are stored flat, so reads need
 * no JOIN; the uuid {@code id} travels as text with a {@code ::uuid} cast. What was found loads in one batched
 * query keyed on the watch-id set (no N+1).
 */
@Mapper
interface EcologyWatchMapper {

    String COLUMNS = """
            id, observed_by, target_domain, target_rank, target_name, target_count, target_stage, started_on,
            duration_seconds, zone_name, sub_zone_name, area_lat, area_lon, notes
            """;

    @Select("SELECT " + COLUMNS + " FROM watch WHERE id = #{id}::uuid")
    EcologyWatchDbo selectById(String id);

    @Select("""
            <script>
            SELECT id, observed_by, target_domain, target_rank, target_name, target_count, target_stage, started_on,
                   duration_seconds, zone_name, sub_zone_name, area_lat, area_lon, notes
            FROM watch WHERE id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    List<EcologyWatchDbo> selectByIdSet(@Param("ids") Collection<String> ids);

    @Select("""
            <script>
            SELECT id, observed_by, target_domain, target_rank, target_name, target_count, target_stage, started_on,
                   duration_seconds, zone_name, sub_zone_name, area_lat, area_lon, notes
            FROM watch WHERE observed_by = #{observedBy} AND id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            ORDER BY started_on DESC, id
            </script>
            """)
    List<EcologyWatchDbo> selectByNaturalistAndIds(@Param("observedBy") String observedBy,
                                                   @Param("ids") Collection<String> ids);

    @Select("SELECT " + COLUMNS + " FROM watch ORDER BY id LIMIT #{limit} OFFSET #{offset}")
    List<EcologyWatchDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM watch ORDER BY id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Select("""
            SELECT id, observed_by, target_domain, target_rank, target_name, target_count, target_stage, started_on,
                   duration_seconds, zone_name, sub_zone_name, area_lat, area_lon, notes
            FROM watch WHERE observed_by = #{observedBy}
            ORDER BY started_on DESC, id LIMIT #{limit} OFFSET #{offset}
            """)
    List<EcologyWatchDbo> selectByNaturalistPage(@Param("observedBy") String observedBy,
                                                 @Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            <script>
            SELECT id, observed_by, target_domain, target_rank, target_name, target_count, target_stage, started_on,
                   duration_seconds, zone_name, sub_zone_name, area_lat, area_lon, notes
            FROM watch WHERE observed_by = #{owner}
            <if test='at != null'>
                AND (started_on &lt; #{at} OR (started_on = #{at} AND id &gt; #{tie}::uuid))
            </if>
            ORDER BY started_on DESC, id LIMIT #{limit}
            </script>
            """)
    List<EcologyWatchDbo> selectByNaturalistOlderThan(@Param("owner") String owner, @Param("at") Instant at,
                                                      @Param("tie") String tie, @Param("limit") int limit);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM watch WHERE observed_by = #{observedBy}
                ORDER BY started_on DESC, id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countByNaturalistInWindow(@Param("observedBy") String observedBy,
                                  @Param("skip") int skip, @Param("window") int window);

    @Select("""
            <script>
            SELECT id, observed_by, target_domain, target_rank, target_name, target_count, target_stage, started_on,
                   duration_seconds, zone_name, sub_zone_name, area_lat, area_lon, notes
            FROM watch
            WHERE observed_by = #{observedBy} AND (
                (target_domain, target_rank, target_name) IN
                <foreach item='k' collection='keys' open='(' separator=',' close=')'>(#{k.domain}, #{k.rank}, #{k.name})</foreach>
                OR id IN (
                    SELECT watch_id FROM watch_found WHERE (subject_domain, subject_rank, subject_name) IN
                    <foreach item='k' collection='keys' open='(' separator=',' close=')'>(#{k.domain}, #{k.rank}, #{k.name})</foreach>
                )
            )
            ORDER BY started_on DESC, id
            </script>
            """)
    List<EcologyWatchDbo> selectByNaturalistAndParticipants(
            @Param("observedBy") String observedBy, @Param("keys") Collection<EcologyRefKey> keys);

    @Select("""
            <script>
            SELECT watch_id, ordinal, subject_domain, subject_rank, subject_name, kind, count
            FROM watch_found WHERE watch_id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            ORDER BY watch_id, ordinal
            </script>
            """)
    List<EcologyWatchFoundDbo> selectFound(@Param("ids") Collection<String> ids);

    @Insert("""
            INSERT INTO watch (id, observed_by, target_domain, target_rank, target_name, target_count, target_stage,
                started_on, duration_seconds, zone_name, sub_zone_name, area_lat, area_lon, notes)
            VALUES (#{id}::uuid, #{observedBy}, #{targetDomain}, #{targetRank}, #{targetName}, #{targetCount},
                #{targetStage}, #{startedOn}, #{durationSeconds}, #{zoneName}, #{subZoneName}, #{areaLat}, #{areaLon},
                #{notes})
            """)
    void insert(EcologyWatchDbo dbo);

    @Update("""
            UPDATE watch SET
                observed_by = #{observedBy}, target_domain = #{targetDomain}, target_rank = #{targetRank},
                target_name = #{targetName}, target_count = #{targetCount}, target_stage = #{targetStage},
                started_on = #{startedOn}, duration_seconds = #{durationSeconds}, zone_name = #{zoneName},
                sub_zone_name = #{subZoneName}, area_lat = #{areaLat}, area_lon = #{areaLon}, notes = #{notes}
            WHERE id = #{id}::uuid
            """)
    int updateById(EcologyWatchDbo dbo);

    @Insert("""
            INSERT INTO watch_found (watch_id, ordinal, subject_domain, subject_rank, subject_name, kind, count)
            VALUES (#{watchId}::uuid, #{ordinal}, #{subjectDomain}, #{subjectRank}, #{subjectName}, #{kind}, #{count})
            """)
    void insertFound(EcologyWatchFoundDbo dbo);

    @Delete("DELETE FROM watch_found WHERE watch_id = #{id}::uuid")
    void deleteFound(String id);

    @Delete("DELETE FROM watch WHERE id = #{id}::uuid")
    void deleteById(String id);
}
