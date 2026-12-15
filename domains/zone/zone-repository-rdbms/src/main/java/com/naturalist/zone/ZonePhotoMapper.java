package com.naturalist.zone;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/**
 * MyBatis mapper for the {@code zone_photo} table. The uuid ids travel as text with a {@code ::uuid} cast; the zone
 * is a real foreign key on {@code zone_info(id)}: reads JOIN it to project the zone's UUID, writes select the id from
 * the UUID (zero rows when the zone is absent).
 */
@Mapper
interface ZonePhotoMapper {

    String COLUMNS = "p.id, z.zone_id AS zone, p.taken_on, p.date_added, p.resource_name";
    String FROM = " FROM zone_photo p JOIN zone_info z ON z.id = p.zone_id ";

    @Select("SELECT " + COLUMNS + FROM + "WHERE p.id = #{id}::uuid")
    ZonePhotoDbo selectById(String id);

    @Select("""
            <script>
            SELECT p.id, z.zone_id AS zone, p.taken_on, p.date_added, p.resource_name
            FROM zone_photo p JOIN zone_info z ON z.id = p.zone_id
            WHERE p.id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    List<ZonePhotoDbo> selectByIdSet(@Param("ids") Collection<String> ids);

    @Select("SELECT " + COLUMNS + FROM + "WHERE z.zone_id = #{zone}::uuid ORDER BY p.taken_on DESC, p.date_added DESC, p.id")
    List<ZonePhotoDbo> selectByZone(String zone);

    @Select("SELECT " + COLUMNS + FROM + "ORDER BY p.id LIMIT #{limit} OFFSET #{offset}")
    List<ZonePhotoDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM zone_photo ORDER BY id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Insert("""
            INSERT INTO zone_photo (id, zone_id, taken_on, date_added, resource_name)
            SELECT #{id}::uuid, z.id, #{takenOn}, #{dateAdded}, #{resourceName}
            FROM zone_info z WHERE z.zone_id = #{zone}::uuid
            """)
    int insert(ZonePhotoDbo dbo);

    @Update("""
            UPDATE zone_photo SET
                zone_id = (SELECT id FROM zone_info WHERE zone_id = #{zone}::uuid), taken_on = #{takenOn},
                date_added = #{dateAdded}, resource_name = #{resourceName}
            WHERE id = #{id}::uuid
            """)
    int updateById(ZonePhotoDbo dbo);

    @Delete("DELETE FROM zone_photo WHERE id = #{id}::uuid")
    void deleteById(String id);
}
