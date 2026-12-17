package com.naturalist.ecology.journal;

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
 * MyBatis mapper for {@code pending_identification}; the uuid ids travel as text with a {@code ::uuid} cast, and the
 * three {@code jsonb} columns as text (written with a {@code ::jsonb} cast, read back {@code ::text}). A claim is one
 * {@code UPDATE} guarded by the row's own state, so two workers cannot both win it: the affected-row count says who did.
 */
@Mapper
interface EcologyPendingIdentificationMapper {

    String COLUMNS = """
            id, naturalist, searched::text AS searched, interactions::text AS interactions, observed_on, zone_id,
            sub_zone_name, area_lat, area_lon, notes, target, count, stage, location, correcting, photo, status,
            submitted_at, attempted_at, answer::text AS answer, failure_reason, failure_limit, failure_reset_at
            """;

    @Select("SELECT " + COLUMNS + " FROM pending_identification WHERE id = #{id}::uuid")
    EcologyPendingIdentificationDbo selectById(String id);

    @Select("<script>SELECT " + COLUMNS + " FROM pending_identification WHERE id IN"
            + " <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach></script>")
    List<EcologyPendingIdentificationDbo> selectByIdSet(@Param("ids") Collection<String> ids);

    @Select("SELECT " + COLUMNS + " FROM pending_identification ORDER BY id LIMIT #{limit} OFFSET #{offset}")
    List<EcologyPendingIdentificationDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM pending_identification ORDER BY id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Select("SELECT " + COLUMNS + " FROM pending_identification WHERE naturalist = #{naturalist}"
            + " ORDER BY submitted_at DESC, id LIMIT #{limit} OFFSET #{offset}")
    List<EcologyPendingIdentificationDbo> selectByNaturalistPage(@Param("naturalist") String naturalist,
                                                                 @Param("limit") int limit,
                                                                 @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM pending_identification WHERE naturalist = #{naturalist}
                ORDER BY submitted_at DESC, id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countByNaturalistInWindow(@Param("naturalist") String naturalist, @Param("skip") int skip,
                                  @Param("window") int window);

    @Select("SELECT count(*) FROM pending_identification WHERE naturalist = #{naturalist} AND status = 'WAITING'")
    int countWaiting(String naturalist);

    @Select("SELECT " + COLUMNS + " FROM pending_identification WHERE status = 'WAITING'"
            + " AND (attempted_at IS NULL OR attempted_at < #{staleBefore})"
            + " ORDER BY submitted_at, id LIMIT #{limit} OFFSET #{offset}")
    List<EcologyPendingIdentificationDbo> selectClaimablePage(@Param("staleBefore") Instant staleBefore,
                                                              @Param("limit") int limit,
                                                              @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM pending_identification WHERE status = 'WAITING'
                AND (attempted_at IS NULL OR attempted_at < #{staleBefore})
                ORDER BY submitted_at, id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countClaimableInWindow(@Param("staleBefore") Instant staleBefore, @Param("skip") int skip,
                               @Param("window") int window);

    @Select("SELECT " + COLUMNS + " FROM pending_identification WHERE status <> 'WAITING'"
            + " AND submitted_at < #{before} ORDER BY submitted_at, id LIMIT #{limit} OFFSET #{offset}")
    List<EcologyPendingIdentificationDbo> selectSettledBeforePage(@Param("before") Instant before,
                                                                  @Param("limit") int limit,
                                                                  @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM pending_identification WHERE status <> 'WAITING' AND submitted_at < #{before}
                ORDER BY submitted_at, id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countSettledBeforeInWindow(@Param("before") Instant before, @Param("skip") int skip,
                                   @Param("window") int window);

    @Insert("""
            INSERT INTO pending_identification (id, naturalist, searched, interactions, observed_on, zone_id,
                sub_zone_name, area_lat, area_lon, notes, target, count, stage, location, correcting, photo, status,
                submitted_at, attempted_at, answer, failure_reason, failure_limit, failure_reset_at)
            VALUES (#{id}::uuid, #{naturalist}, #{searched}::jsonb, #{interactions}::jsonb, #{observedOn},
                #{zoneId}::uuid, #{subZoneName}, #{areaLat}, #{areaLon}, #{notes}, #{target}, #{count}, #{stage},
                #{location}, #{correcting}::uuid, #{photo}, #{status}, #{submittedAt}, #{attemptedAt},
                #{answer}::jsonb, #{failureReason}, #{failureLimit}, #{failureResetAt})
            """)
    void insert(EcologyPendingIdentificationDbo dbo);

    @Update("""
            UPDATE pending_identification SET naturalist = #{naturalist}, searched = #{searched}::jsonb,
                interactions = #{interactions}::jsonb, observed_on = #{observedOn}, zone_id = #{zoneId}::uuid,
                sub_zone_name = #{subZoneName}, area_lat = #{areaLat}, area_lon = #{areaLon}, notes = #{notes},
                target = #{target}, count = #{count}, stage = #{stage}, location = #{location},
                correcting = #{correcting}::uuid, photo = #{photo}, status = #{status},
                submitted_at = #{submittedAt}, attempted_at = #{attemptedAt}, answer = #{answer}::jsonb,
                failure_reason = #{failureReason}, failure_limit = #{failureLimit},
                failure_reset_at = #{failureResetAt}
            WHERE id = #{id}::uuid
            """)
    int updateById(EcologyPendingIdentificationDbo dbo);

    /** The one statement of a claim: affected rows are 1 when this call won it and 0 when it did not. */
    @Update("""
            UPDATE pending_identification SET attempted_at = #{now}
            WHERE id = #{id}::uuid AND status = 'WAITING'
                AND (attempted_at IS NULL OR attempted_at < #{staleBefore})
            """)
    int claim(@Param("id") String id, @Param("now") Instant now, @Param("staleBefore") Instant staleBefore);

    @Update("UPDATE pending_identification SET attempted_at = NULL WHERE id = #{id}::uuid AND status = 'WAITING'")
    int releaseClaim(String id);

    /** The worker's answer, written only over a row still {@code WAITING}: affected rows are 1 when it was written. */
    @Update("""
            UPDATE pending_identification SET naturalist = #{naturalist}, searched = #{searched}::jsonb,
                interactions = #{interactions}::jsonb, observed_on = #{observedOn}, zone_id = #{zoneId}::uuid,
                sub_zone_name = #{subZoneName}, area_lat = #{areaLat}, area_lon = #{areaLon}, notes = #{notes},
                target = #{target}, count = #{count}, stage = #{stage}, location = #{location},
                correcting = #{correcting}::uuid, photo = #{photo}, status = #{status},
                submitted_at = #{submittedAt}, attempted_at = #{attemptedAt}, answer = #{answer}::jsonb,
                failure_reason = #{failureReason}, failure_limit = #{failureLimit},
                failure_reset_at = #{failureResetAt}
            WHERE id = #{id}::uuid AND status = 'WAITING'
            """)
    int settleById(EcologyPendingIdentificationDbo dbo);

    /** A retry, written only over a row no longer {@code WAITING}: affected rows are 1 when it was written. */
    @Update("""
            UPDATE pending_identification SET naturalist = #{naturalist}, searched = #{searched}::jsonb,
                interactions = #{interactions}::jsonb, observed_on = #{observedOn}, zone_id = #{zoneId}::uuid,
                sub_zone_name = #{subZoneName}, area_lat = #{areaLat}, area_lon = #{areaLon}, notes = #{notes},
                target = #{target}, count = #{count}, stage = #{stage}, location = #{location},
                correcting = #{correcting}::uuid, photo = #{photo}, status = #{status},
                submitted_at = #{submittedAt}, attempted_at = #{attemptedAt}, answer = #{answer}::jsonb,
                failure_reason = #{failureReason}, failure_limit = #{failureLimit},
                failure_reset_at = #{failureResetAt}
            WHERE id = #{id}::uuid AND status <> 'WAITING'
            """)
    int resubmitById(EcologyPendingIdentificationDbo dbo);

    /** Deletes the row only while it is settled: affected rows are 1 when it was deleted. */
    @Delete("DELETE FROM pending_identification WHERE id = #{id}::uuid AND status <> 'WAITING'")
    int deleteSettledById(String id);

    /** Deletes the row only while it is {@code WAITING}: affected rows are 1 when it was deleted. */
    @Delete("DELETE FROM pending_identification WHERE id = #{id}::uuid AND status = 'WAITING'")
    int deleteWaitingById(String id);

    @Delete("DELETE FROM pending_identification WHERE id = #{id}::uuid")
    void deleteById(String id);
}
