package com.naturalist.ecology.journal;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/** MyBatis mapper for {@code sighting_photo}; the uuid ids travel as text with a {@code ::uuid} cast. */
@Mapper
interface EcologySightingPhotoMapper {

    String COLUMNS = "id, sighting_id, date_added, resource_name";

    @Select("SELECT " + COLUMNS + " FROM sighting_photo WHERE id = #{id}::uuid")
    EcologySightingPhotoDbo selectById(String id);

    @Select("""
            <script>
            SELECT id, sighting_id, date_added, resource_name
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
            SELECT id, sighting_id, date_added, resource_name
            FROM sighting_photo WHERE sighting_id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            ORDER BY date_added, id
            </script>
            """)
    List<EcologySightingPhotoDbo> selectBySightings(@Param("ids") Collection<String> ids);

    @Select("SELECT count(*) FROM sighting WHERE id = #{id}::uuid")
    int countSighting(String id);

    @Insert("""
            INSERT INTO sighting_photo (id, sighting_id, date_added, resource_name)
            VALUES (#{id}::uuid, #{sightingId}::uuid, #{dateAdded}, #{resourceName})
            """)
    void insert(EcologySightingPhotoDbo dbo);

    @Update("""
            UPDATE sighting_photo SET sighting_id = #{sightingId}::uuid, date_added = #{dateAdded},
                resource_name = #{resourceName}
            WHERE id = #{id}::uuid
            """)
    int updateById(EcologySightingPhotoDbo dbo);

    @Delete("DELETE FROM sighting_photo WHERE id = #{id}::uuid")
    void deleteById(String id);

    @Delete("DELETE FROM sighting_photo WHERE sighting_id = #{sightingId}::uuid")
    void deleteBySighting(String sightingId);
}
