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
 * MyBatis mapper for {@code sighting} and its {@code sighting_participant}, {@code sighting_interaction} and
 * {@code sighting_candidate} children. Every reference is stored flat, so reads need no JOIN; the uuid
 * {@code id} travels as text with a {@code ::uuid} cast. Each child table loads in one batched query keyed on the
 * parent id set (no N+1).
 */
@Mapper
interface EcologySightingMapper {

    String COLUMNS = """
            id, observed_by, observed_on, zone_id, sub_zone_name, area_lat, area_lon, notes,
            identification_confidence, identification_evidence
            """;

    @Select("SELECT " + COLUMNS + " FROM sighting WHERE id = #{id}::uuid")
    EcologySightingDbo selectById(String id);

    @Select("""
            <script>
            SELECT id, observed_by, observed_on, zone_id, sub_zone_name, area_lat, area_lon, notes,
                   identification_confidence, identification_evidence
            FROM sighting WHERE id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    List<EcologySightingDbo> selectByIdSet(@Param("ids") Collection<String> ids);

    @Select("""
            <script>
            SELECT id, observed_by, observed_on, zone_id, sub_zone_name, area_lat, area_lon, notes,
                   identification_confidence, identification_evidence
            FROM sighting WHERE observed_by = #{observedBy} AND id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            ORDER BY observed_on DESC, id
            </script>
            """)
    List<EcologySightingDbo> selectByNaturalistAndIds(@Param("observedBy") String observedBy,
                                                      @Param("ids") Collection<String> ids);

    @Select("SELECT " + COLUMNS + " FROM sighting ORDER BY id LIMIT #{limit} OFFSET #{offset}")
    List<EcologySightingDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM sighting ORDER BY id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Select("""
            SELECT id, observed_by, observed_on, zone_id, sub_zone_name, area_lat, area_lon, notes,
                   identification_confidence, identification_evidence
            FROM sighting WHERE observed_by = #{observedBy}
            ORDER BY observed_on DESC, id LIMIT #{limit} OFFSET #{offset}
            """)
    List<EcologySightingDbo> selectByNaturalistPage(@Param("observedBy") String observedBy,
                                                    @Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            <script>
            SELECT id, observed_by, observed_on, zone_id, sub_zone_name, area_lat, area_lon, notes,
                   identification_confidence, identification_evidence
            FROM sighting WHERE observed_by = #{owner}
            <if test='at != null'>
                AND (observed_on &lt; #{at} OR (observed_on = #{at} AND id &gt; #{tie}::uuid))
            </if>
            ORDER BY observed_on DESC, id LIMIT #{limit}
            </script>
            """)
    List<EcologySightingDbo> selectByNaturalistOlderThan(@Param("owner") String owner, @Param("at") Instant at,
                                                         @Param("tie") String tie, @Param("limit") int limit);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM sighting WHERE observed_by = #{observedBy}
                ORDER BY observed_on DESC, id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countByNaturalistInWindow(@Param("observedBy") String observedBy,
                                  @Param("skip") int skip, @Param("window") int window);

    @Select("""
            <script>
            SELECT id, observed_by, observed_on, zone_id, sub_zone_name, area_lat, area_lon, notes,
                   identification_confidence, identification_evidence
            FROM sighting
            WHERE observed_by = #{observedBy} AND id IN (
                SELECT sighting_id FROM sighting_participant WHERE (subject_domain, subject_rank, subject_name) IN
                <foreach item='r' collection='refs' open='(' separator=',' close=')'>(#{r.domain}, #{r.rank}, #{r.name})</foreach>
            )
            ORDER BY observed_on DESC, id
            </script>
            """)
    List<EcologySightingDbo> selectByNaturalistAndParticipants(
            @Param("observedBy") String observedBy, @Param("refs") Collection<OrganismRefCriteria> refs);

    @Select("""
            SELECT id, observed_by, observed_on, zone_id, sub_zone_name, area_lat, area_lon, notes,
                   identification_confidence, identification_evidence
            FROM sighting
            WHERE observed_by = #{observedBy} AND id IN (
                SELECT sighting_id FROM sighting_participant
                WHERE subject_domain = #{ref.domain} AND subject_rank = #{ref.rank} AND subject_name = #{ref.name}
            )
            ORDER BY observed_on DESC, id LIMIT #{limit} OFFSET #{offset}
            """)
    List<EcologySightingDbo> selectByNaturalistAndParticipantPage(
            @Param("observedBy") String observedBy, @Param("ref") OrganismRefCriteria ref,
            @Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM sighting
                WHERE observed_by = #{observedBy} AND id IN (
                    SELECT sighting_id FROM sighting_participant
                    WHERE subject_domain = #{ref.domain} AND subject_rank = #{ref.rank} AND subject_name = #{ref.name}
                )
                ORDER BY observed_on DESC, id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countByNaturalistAndParticipantInWindow(@Param("observedBy") String observedBy,
                                                @Param("ref") OrganismRefCriteria ref,
                                                @Param("skip") int skip, @Param("window") int window);

    /** The distinct stored references of one domain in one naturalist's sightings; only the subject columns are read. */
    @Select("""
            SELECT DISTINCT p.subject_domain, p.subject_rank, p.subject_name
            FROM sighting_participant p JOIN sighting s ON s.id = p.sighting_id
            WHERE s.observed_by = #{observedBy} AND p.subject_domain = #{domain}
            """)
    List<EcologySightingParticipantDbo> selectParticipantSubjects(@Param("observedBy") String observedBy,
                                                                  @Param("domain") String domain);

    /**
     * The distinct participants of each of one naturalist's sightings in one zone; only the sighting id and the
     * subject columns are read. Bounded by the participants recorded in that zone.
     */
    @Select("""
            SELECT DISTINCT p.sighting_id, p.subject_domain, p.subject_rank, p.subject_name
            FROM sighting_participant p JOIN sighting s ON s.id = p.sighting_id
            WHERE s.observed_by = #{observedBy} AND s.zone_id = #{zoneId}::uuid
            """)
    List<EcologySightingParticipantDbo> selectZoneParticipants(@Param("observedBy") String observedBy,
                                                               @Param("zoneId") String zoneId);

    /**
     * The distinct interactions of each of one naturalist's sightings in one zone; the ordinal is not read.
     * Bounded by the interactions recorded in that zone.
     */
    @Select("""
            SELECT DISTINCT i.sighting_id, i.subject_domain, i.subject_rank, i.subject_name, i.kind,
                   i.object_domain, i.object_rank, i.object_name
            FROM sighting_interaction i JOIN sighting s ON s.id = i.sighting_id
            WHERE s.observed_by = #{observedBy} AND s.zone_id = #{zoneId}::uuid
            """)
    List<EcologySightingInteractionDbo> selectZoneInteractions(@Param("observedBy") String observedBy,
                                                               @Param("zoneId") String zoneId);

    String ZONE_PAIR = """
            WHERE observed_by = #{observedBy} AND zone_id = #{zoneId}::uuid AND id IN (
                SELECT sighting_id FROM sighting_interaction
                WHERE (subject_domain, subject_rank, subject_name, object_domain, object_rank, object_name) IN (
                    (#{a.domain}, #{a.rank}, #{a.name}, #{b.domain}, #{b.rank}, #{b.name}),
                    (#{b.domain}, #{b.rank}, #{b.name}, #{a.domain}, #{a.rank}, #{a.name}))
            )
            """;

    /** One page of a naturalist's sightings in one zone with an interaction between two references, either way. */
    @Select("SELECT " + COLUMNS + " FROM sighting " + ZONE_PAIR
            + " ORDER BY observed_on DESC, id LIMIT #{limit} OFFSET #{offset}")
    List<EcologySightingDbo> selectByNaturalistZoneAndPairPage(
            @Param("observedBy") String observedBy, @Param("zoneId") String zoneId,
            @Param("a") OrganismRefCriteria first, @Param("b") OrganismRefCriteria second,
            @Param("limit") int limit, @Param("offset") int offset);

    @Select("SELECT count(*) FROM (SELECT 1 FROM sighting " + ZONE_PAIR
            + " ORDER BY observed_on DESC, id OFFSET #{skip} LIMIT #{window}) t")
    int countByNaturalistZoneAndPairInWindow(
            @Param("observedBy") String observedBy, @Param("zoneId") String zoneId,
            @Param("a") OrganismRefCriteria first, @Param("b") OrganismRefCriteria second,
            @Param("skip") int skip, @Param("window") int window);

    @Select("""
            <script>
            SELECT sighting_id, ordinal, subject_domain, subject_rank, subject_name, count, stage
            FROM sighting_participant WHERE sighting_id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            ORDER BY sighting_id, ordinal
            </script>
            """)
    List<EcologySightingParticipantDbo> selectParticipants(@Param("ids") Collection<String> ids);

    @Select("""
            <script>
            SELECT sighting_id, ordinal, subject_domain, subject_rank, subject_name, kind,
                   object_domain, object_rank, object_name
            FROM sighting_interaction WHERE sighting_id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            ORDER BY sighting_id, ordinal
            </script>
            """)
    List<EcologySightingInteractionDbo> selectInteractions(@Param("ids") Collection<String> ids);

    @Select("""
            <script>
            SELECT sighting_id, ordinal, scientific_name, common_name, confidence
            FROM sighting_candidate WHERE sighting_id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            ORDER BY sighting_id, ordinal
            </script>
            """)
    List<EcologySightingCandidateDbo> selectCandidates(@Param("ids") Collection<String> ids);

    @Select("SELECT count(*) FROM sighting_photo WHERE sighting_id = #{id}::uuid")
    int countPhotos(String id);

    @Insert("""
            INSERT INTO sighting (id, observed_by, observed_on, zone_id, sub_zone_name, area_lat, area_lon, notes,
                identification_confidence, identification_evidence)
            VALUES (#{id}::uuid, #{observedBy}, #{observedOn}, #{zoneId}::uuid, #{subZoneName}, #{areaLat}, #{areaLon},
                #{notes}, #{identificationConfidence}, #{identificationEvidence})
            """)
    void insert(EcologySightingDbo dbo);

    @Update("""
            UPDATE sighting SET
                observed_by = #{observedBy}, observed_on = #{observedOn}, zone_id = #{zoneId}::uuid,
                sub_zone_name = #{subZoneName}, area_lat = #{areaLat}, area_lon = #{areaLon}, notes = #{notes},
                identification_confidence = #{identificationConfidence},
                identification_evidence = #{identificationEvidence}
            WHERE id = #{id}::uuid
            """)
    int updateById(EcologySightingDbo dbo);

    @Insert("""
            INSERT INTO sighting_participant (sighting_id, ordinal, subject_domain, subject_rank, subject_name, count, stage)
            VALUES (#{sightingId}::uuid, #{ordinal}, #{subjectDomain}, #{subjectRank}, #{subjectName}, #{count}, #{stage})
            """)
    void insertParticipant(EcologySightingParticipantDbo dbo);

    @Insert("""
            INSERT INTO sighting_interaction (sighting_id, ordinal, subject_domain, subject_rank, subject_name, kind,
                object_domain, object_rank, object_name)
            VALUES (#{sightingId}::uuid, #{ordinal}, #{subjectDomain}, #{subjectRank}, #{subjectName}, #{kind},
                #{objectDomain}, #{objectRank}, #{objectName})
            """)
    void insertInteraction(EcologySightingInteractionDbo dbo);

    @Insert("""
            INSERT INTO sighting_candidate (sighting_id, ordinal, scientific_name, common_name, confidence)
            VALUES (#{sightingId}::uuid, #{ordinal}, #{scientificName}, #{commonName}, #{confidence})
            """)
    void insertCandidate(EcologySightingCandidateDbo dbo);

    @Delete("DELETE FROM sighting_participant WHERE sighting_id = #{id}::uuid")
    void deleteParticipants(String id);

    @Delete("DELETE FROM sighting_interaction WHERE sighting_id = #{id}::uuid")
    void deleteInteractions(String id);

    @Delete("DELETE FROM sighting_candidate WHERE sighting_id = #{id}::uuid")
    void deleteCandidates(String id);

    @Delete("DELETE FROM sighting WHERE id = #{id}::uuid")
    void deleteById(String id);
}
