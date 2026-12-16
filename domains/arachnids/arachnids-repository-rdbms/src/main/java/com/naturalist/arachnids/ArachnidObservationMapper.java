package com.naturalist.arachnids;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/**
 * MyBatis mapper for {@code arachnid_observation} + its {@code arachnid_observation_candidate} child.
 * All references are stored flat (naturalist slug, rank+slug subject), so reads need no JOIN; the uuid
 * {@code id} travels as text with a {@code ::uuid} cast. Candidates load in one batched query keyed on
 * the observation-id set (no N+1).
 */
@Mapper
interface ArachnidObservationMapper {

    String COLUMNS = """
            id, observed_by, subject_rank, subject, observed_on, notes, location, area_lat, area_lon,
            identification_confidence, identification_evidence
            """;

    @Select("SELECT " + COLUMNS + " FROM arachnid_observation WHERE id = #{id}::uuid")
    ArachnidObservationDbo selectById(String id);

    @Select("""
            <script>
            SELECT id, observed_by, subject_rank, subject, observed_on, notes, location, area_lat, area_lon,
                   identification_confidence, identification_evidence
            FROM arachnid_observation WHERE id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    List<ArachnidObservationDbo> selectByIdSet(@Param("ids") Collection<String> ids);

    @Select("SELECT " + COLUMNS + " FROM arachnid_observation ORDER BY id LIMIT #{limit} OFFSET #{offset}")
    List<ArachnidObservationDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM arachnid_observation ORDER BY id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Select("""
            <script>
            SELECT observation_id, ordinal, scientific_name, common_name, confidence
            FROM arachnid_observation_candidate WHERE observation_id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            ORDER BY observation_id, ordinal
            </script>
            """)
    List<ArachnidObservationCandidateDbo> selectCandidates(@Param("ids") Collection<String> ids);

    @Insert("""
            INSERT INTO arachnid_observation (id, observed_by, subject_rank, subject, observed_on, notes, location, area_lat, area_lon,
                identification_confidence, identification_evidence)
            VALUES (#{id}::uuid, #{observedBy}, #{subjectRank}, #{subject}, #{observedOn}, #{notes}, #{location}, #{areaLat}, #{areaLon},
                #{identificationConfidence}, #{identificationEvidence})
            """)
    void insert(ArachnidObservationDbo dbo);

    @Update("""
            UPDATE arachnid_observation SET
                observed_by = #{observedBy}, subject_rank = #{subjectRank}, subject = #{subject},
                observed_on = #{observedOn}, notes = #{notes}, location = #{location},
                area_lat = #{areaLat}, area_lon = #{areaLon},
                identification_confidence = #{identificationConfidence}, identification_evidence = #{identificationEvidence}
            WHERE id = #{id}::uuid
            """)
    int updateById(ArachnidObservationDbo dbo);

    @Insert("""
            INSERT INTO arachnid_observation_candidate (observation_id, ordinal, scientific_name, common_name, confidence)
            VALUES (#{observationId}::uuid, #{ordinal}, #{scientificName}, #{commonName}, #{confidence})
            """)
    void insertCandidate(ArachnidObservationCandidateDbo dbo);

    @Delete("DELETE FROM arachnid_observation_candidate WHERE observation_id = #{id}::uuid")
    void deleteCandidates(String id);

    @Delete("""
            <script>
            DELETE FROM arachnid_observation_candidate WHERE observation_id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    void deleteCandidatesByIdSet(@Param("ids") Collection<String> ids);

    @Delete("""
            <script>
            DELETE FROM arachnid_observation WHERE id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    int deleteByIdSet(@Param("ids") Collection<String> ids);
}
