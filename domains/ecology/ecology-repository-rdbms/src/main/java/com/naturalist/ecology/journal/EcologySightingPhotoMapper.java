package com.naturalist.ecology.journal;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/**
 * MyBatis mapper for {@code sighting_photo} and its {@code sighting_photo_subject} rows; the uuid ids travel as
 * text with a {@code ::uuid} cast.
 */
@Mapper
interface EcologySightingPhotoMapper {

    String COLUMNS = "id, sighting_id, date_added, photo_id, share_subject_domain, share_subject_rank,"
            + " share_subject_name, share_status, share_submitted_on, share_reviewed_on, share_note";

    @Select("SELECT " + COLUMNS + " FROM sighting_photo WHERE id = #{id}::uuid")
    EcologySightingPhotoDbo selectById(String id);

    @Select("""
            <script>
            SELECT id, sighting_id, date_added, photo_id, share_subject_domain, share_subject_rank,
                share_subject_name, share_status, share_submitted_on, share_reviewed_on, share_note
            FROM sighting_photo WHERE id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    List<EcologySightingPhotoDbo> selectByIdSet(@Param("ids") Collection<String> ids);

    @Select("SELECT " + COLUMNS + " FROM sighting_photo ORDER BY id LIMIT #{limit} OFFSET #{offset}")
    List<EcologySightingPhotoDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM sighting_photo ORDER BY id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Select("""
            <script>
            SELECT id, sighting_id, date_added, photo_id, share_subject_domain, share_subject_rank,
                share_subject_name, share_status, share_submitted_on, share_reviewed_on, share_note
            FROM sighting_photo WHERE sighting_id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            ORDER BY date_added, id
            </script>
            """)
    List<EcologySightingPhotoDbo> selectBySightings(@Param("ids") Collection<String> ids);

    @Select("SELECT " + COLUMNS + " FROM sighting_photo WHERE share_status = #{status}"
            + " ORDER BY share_submitted_on, id LIMIT #{limit} OFFSET #{offset}")
    List<EcologySightingPhotoDbo> selectPageByShareStatus(@Param("status") String status, @Param("limit") int limit,
                                                          @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM sighting_photo WHERE share_status = #{status}
                ORDER BY share_submitted_on, id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countByShareStatusInWindow(@Param("status") String status, @Param("skip") int skip,
                                   @Param("window") int window);

    @Select("SELECT count(*) FROM sighting WHERE id = #{id}::uuid")
    int countSighting(String id);

    @Insert("""
            INSERT INTO sighting_photo (id, sighting_id, date_added, photo_id, share_subject_domain, share_subject_rank,
                share_subject_name, share_status, share_submitted_on, share_reviewed_on, share_note)
            VALUES (#{id}::uuid, #{sightingId}::uuid, #{dateAdded}, #{photoId}::uuid, #{shareSubjectDomain},
                #{shareSubjectRank}, #{shareSubjectName}, #{shareStatus}, #{shareSubmittedOn}, #{shareReviewedOn},
                #{shareNote})
            """)
    void insert(EcologySightingPhotoDbo dbo);

    @Update("""
            UPDATE sighting_photo SET sighting_id = #{sightingId}::uuid, date_added = #{dateAdded},
                photo_id = #{photoId}::uuid, share_subject_domain = #{shareSubjectDomain},
                share_subject_rank = #{shareSubjectRank}, share_subject_name = #{shareSubjectName},
                share_status = #{shareStatus}, share_submitted_on = #{shareSubmittedOn},
                share_reviewed_on = #{shareReviewedOn}, share_note = #{shareNote}
            WHERE id = #{id}::uuid
            """)
    int updateById(EcologySightingPhotoDbo dbo);

    @Delete("DELETE FROM sighting_photo WHERE id = #{id}::uuid")
    void deleteById(String id);

    @Delete("DELETE FROM sighting_photo WHERE sighting_id = #{sightingId}::uuid")
    void deleteBySighting(String sightingId);

    @Select("""
            <script>
            SELECT photo_id, ordinal, subject_domain, subject_rank, subject_name
            FROM sighting_photo_subject WHERE photo_id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            ORDER BY photo_id, ordinal
            </script>
            """)
    List<EcologySightingPhotoSubjectDbo> selectSubjects(@Param("ids") Collection<String> ids);

    @Insert("""
            INSERT INTO sighting_photo_subject (photo_id, ordinal, subject_domain, subject_rank, subject_name)
            VALUES (#{photoId}::uuid, #{ordinal}, #{subjectDomain}, #{subjectRank}, #{subjectName})
            """)
    void insertSubject(EcologySightingPhotoSubjectDbo dbo);

    @Delete("DELETE FROM sighting_photo_subject WHERE photo_id = #{photoId}::uuid")
    void deleteSubjects(String photoId);

    @Delete("""
            DELETE FROM sighting_photo_subject
            WHERE photo_id IN (SELECT id FROM sighting_photo WHERE sighting_id = #{sightingId}::uuid)
            """)
    void deleteSubjectsBySighting(String sightingId);
}
