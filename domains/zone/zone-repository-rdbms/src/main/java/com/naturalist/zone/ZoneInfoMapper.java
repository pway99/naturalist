package com.naturalist.zone;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/**
 * MyBatis mapper for the {@code zone_info} table. Snake_case columns auto-map to the DBO's camelCase
 * fields; identity at the port is the zone's UUID ({@code zone_id}); {@code id} is the DB-generated identity.
 */
@Mapper
interface ZoneInfoMapper {

    String COLUMNS = "id, zone_id, name, type, owner_name, sharing";

    @Select("SELECT " + COLUMNS + " FROM zone_info WHERE zone_id = #{zoneId}::uuid")
    ZoneInfoDbo selectByZoneId(String zoneId);

    @Select("""
            <script>
            SELECT id, zone_id, name, type, owner_name, sharing
            FROM zone_info WHERE zone_id IN
            <foreach item='z' collection='zoneIds' open='(' separator=',' close=')'>#{z}::uuid</foreach>
            </script>
            """)
    List<ZoneInfoDbo> selectByZoneIds(@Param("zoneIds") Collection<String> zoneIds);

    @Select("SELECT " + COLUMNS + " FROM zone_info ORDER BY name, zone_id")
    List<ZoneInfoDbo> selectAll();

    @Select("SELECT " + COLUMNS + " FROM zone_info WHERE owner_name = #{naturalist} OR sharing = 'EVERYONE' ORDER BY name, zone_id")
    List<ZoneInfoDbo> selectVisibleTo(String naturalist);

    @Select("SELECT " + COLUMNS + " FROM zone_info WHERE owner_name = #{owner} AND lower(name) = lower(#{name})")
    ZoneInfoDbo selectByOwnerAndName(@Param("owner") String owner, @Param("name") String name);

    @Select("SELECT " + COLUMNS + " FROM zone_info ORDER BY zone_id LIMIT #{limit} OFFSET #{offset}")
    List<ZoneInfoDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM zone_info ORDER BY zone_id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Insert("INSERT INTO zone_info (zone_id, name, type, owner_name, sharing) VALUES (#{zoneId}::uuid, #{name}, #{type}, #{ownerName}, #{sharing})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    void insert(ZoneInfoDbo dbo);

    @Update("UPDATE zone_info SET name = #{name}, type = #{type}, owner_name = #{ownerName}, sharing = #{sharing} WHERE zone_id = #{zoneId}::uuid")
    int updateByZoneId(ZoneInfoDbo dbo);
}
