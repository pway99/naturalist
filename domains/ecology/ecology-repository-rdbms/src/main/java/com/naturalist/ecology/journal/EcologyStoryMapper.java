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
 * MyBatis mapper for {@code story} and its {@code story_sighting} and {@code story_stakeout} link tables. The uuid
 * {@code id} travels as text with a {@code ::uuid} cast; each link table loads in one batched query keyed on the
 * story-id set (no N+1).
 */
@Mapper
interface EcologyStoryMapper {

    String COLUMNS = "id, written_by, title, body, written_on";

    @Select("SELECT " + COLUMNS + " FROM story WHERE id = #{id}::uuid")
    EcologyStoryDbo selectById(String id);

    @Select("""
            <script>
            SELECT id, written_by, title, body, written_on
            FROM story WHERE id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    List<EcologyStoryDbo> selectByIdSet(@Param("ids") Collection<String> ids);

    @Select("SELECT " + COLUMNS + " FROM story ORDER BY id LIMIT #{limit} OFFSET #{offset}")
    List<EcologyStoryDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM story ORDER BY id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Select("""
            SELECT id, written_by, title, body, written_on
            FROM story WHERE written_by = #{writtenBy}
            ORDER BY written_on DESC, id LIMIT #{limit} OFFSET #{offset}
            """)
    List<EcologyStoryDbo> selectByNaturalistPage(@Param("writtenBy") String writtenBy,
                                                 @Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            <script>
            SELECT id, written_by, title, body, written_on
            FROM story WHERE written_by = #{owner}
            <if test='at != null'>
                AND (written_on &lt; #{at} OR (written_on = #{at} AND id &gt; #{tie}::uuid))
            </if>
            ORDER BY written_on DESC, id LIMIT #{limit}
            </script>
            """)
    List<EcologyStoryDbo> selectByNaturalistOlderThan(@Param("owner") String owner, @Param("at") Instant at,
                                                      @Param("tie") String tie, @Param("limit") int limit);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM story WHERE written_by = #{writtenBy}
                ORDER BY written_on DESC, id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countByNaturalistInWindow(@Param("writtenBy") String writtenBy,
                                  @Param("skip") int skip, @Param("window") int window);

    @Select("""
            SELECT id, written_by, title, body, written_on
            FROM story
            WHERE id IN (SELECT story_id FROM story_sighting WHERE sighting_id = #{sightingId}::uuid)
            ORDER BY written_on DESC, id
            """)
    List<EcologyStoryDbo> selectBySighting(String sightingId);

    @Select("""
            SELECT id, written_by, title, body, written_on
            FROM story
            WHERE id IN (SELECT story_id FROM story_stakeout WHERE stakeout_id = #{stakeoutId}::uuid)
            ORDER BY written_on DESC, id
            """)
    List<EcologyStoryDbo> selectByStakeout(String stakeoutId);

    @Select("""
            <script>
            SELECT story_id, ordinal, sighting_id
            FROM story_sighting WHERE story_id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            ORDER BY story_id, ordinal
            </script>
            """)
    List<EcologyStorySightingDbo> selectSightings(@Param("ids") Collection<String> ids);

    @Select("""
            <script>
            SELECT story_id, ordinal, stakeout_id
            FROM story_stakeout WHERE story_id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            ORDER BY story_id, ordinal
            </script>
            """)
    List<EcologyStoryStakeoutDbo> selectStakeouts(@Param("ids") Collection<String> ids);

    @Select("""
            <script>
            SELECT id::text FROM sighting WHERE id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    List<String> selectExistingSightingIds(@Param("ids") Collection<String> ids);

    @Select("""
            <script>
            SELECT id::text FROM stakeout WHERE id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    List<String> selectExistingStakeoutIds(@Param("ids") Collection<String> ids);

    @Insert("""
            INSERT INTO story (id, written_by, title, body, written_on)
            VALUES (#{id}::uuid, #{writtenBy}, #{title}, #{body}, #{writtenOn})
            """)
    void insert(EcologyStoryDbo dbo);

    @Update("""
            UPDATE story SET written_by = #{writtenBy}, title = #{title}, body = #{body}, written_on = #{writtenOn}
            WHERE id = #{id}::uuid
            """)
    int updateById(EcologyStoryDbo dbo);

    @Insert("""
            INSERT INTO story_sighting (story_id, ordinal, sighting_id)
            VALUES (#{storyId}::uuid, #{ordinal}, #{sightingId}::uuid)
            """)
    void insertSighting(EcologyStorySightingDbo dbo);

    @Insert("""
            INSERT INTO story_stakeout (story_id, ordinal, stakeout_id)
            VALUES (#{storyId}::uuid, #{ordinal}, #{stakeoutId}::uuid)
            """)
    void insertStakeout(EcologyStoryStakeoutDbo dbo);

    @Delete("DELETE FROM story_sighting WHERE story_id = #{id}::uuid")
    void deleteSightings(String id);

    @Delete("DELETE FROM story_stakeout WHERE story_id = #{id}::uuid")
    void deleteStakeouts(String id);

    @Delete("DELETE FROM story WHERE id = #{id}::uuid")
    void deleteById(String id);
}
