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
 * fields; identity at the port is the slug; {@code id} is the DB-generated identity.
 */
@Mapper
interface ZoneInfoMapper {

    String COLUMNS = "id, name, title, type";

    @Select("SELECT " + COLUMNS + " FROM zone_info WHERE name = #{name}")
    ZoneInfoDbo selectByName(String name);

    @Select("""
            <script>
            SELECT id, name, title, type
            FROM zone_info WHERE name IN
            <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>
            </script>
            """)
    List<ZoneInfoDbo> selectByNameSet(@Param("names") Collection<String> names);

    @Select("SELECT " + COLUMNS + " FROM zone_info ORDER BY name")
    List<ZoneInfoDbo> selectAll();

    @Select("SELECT " + COLUMNS + " FROM zone_info ORDER BY name LIMIT #{limit} OFFSET #{offset}")
    List<ZoneInfoDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM zone_info ORDER BY name OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Insert("INSERT INTO zone_info (name, title, type) VALUES (#{name}, #{title}, #{type})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    void insert(ZoneInfoDbo dbo);

    @Update("UPDATE zone_info SET title = #{title}, type = #{type} WHERE name = #{name}")
    int updateByName(ZoneInfoDbo dbo);
}
