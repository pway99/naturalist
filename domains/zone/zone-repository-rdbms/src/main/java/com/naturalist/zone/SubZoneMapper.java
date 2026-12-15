package com.naturalist.zone;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/**
 * MyBatis mapper for the {@code sub_zone} table. Snake_case columns auto-map to the DBO's camelCase fields;
 * the parent zone is a real foreign key on {@code zone_info(id)}: reads JOIN it to project the zone's UUID,
 * writes nested-select the id from the UUID (zero rows when the zone is absent). {@code selectByZoneIds} is one {@code IN} select over every wanted zone.
 */
@Mapper
interface SubZoneMapper {

    String COLUMNS = """
            s.id, s.name, z.zone_id AS parent_zone, s.position, s.area_sqft, s.surface_habitat_risk,
            s.soil_profile_name, s.pest_pressure_history
            """;
    String FROM = " FROM sub_zone s JOIN zone_info z ON z.id = s.parent_zone_id ";

    @Select("SELECT " + COLUMNS + FROM + "WHERE s.name = #{name}")
    SubZoneDbo selectByName(String name);

    @Select("""
            <script>
            SELECT s.id, s.name, z.zone_id AS parent_zone, s.position, s.area_sqft, s.surface_habitat_risk,
                   s.soil_profile_name, s.pest_pressure_history
            FROM sub_zone s JOIN zone_info z ON z.id = s.parent_zone_id
            WHERE s.name IN
            <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>
            </script>
            """)
    List<SubZoneDbo> selectByNameSet(@Param("names") Collection<String> names);

    @Select("""
            <script>
            SELECT s.id, s.name, z.zone_id AS parent_zone, s.position, s.area_sqft, s.surface_habitat_risk,
                   s.soil_profile_name, s.pest_pressure_history
            FROM sub_zone s JOIN zone_info z ON z.id = s.parent_zone_id
            WHERE z.zone_id IN
            <foreach item='z' collection='zoneIds' open='(' separator=',' close=')'>#{z}::uuid</foreach>
            ORDER BY s.name
            </script>
            """)
    List<SubZoneDbo> selectByZoneIds(@Param("zoneIds") Collection<String> zoneIds);

    @Select("SELECT " + COLUMNS + FROM + "ORDER BY s.name LIMIT #{limit} OFFSET #{offset}")
    List<SubZoneDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM sub_zone ORDER BY name OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Insert("""
            INSERT INTO sub_zone (name, parent_zone_id, position, area_sqft, surface_habitat_risk,
                soil_profile_name, pest_pressure_history)
            SELECT #{name}, id, #{position}, #{areaSqft}, #{surfaceHabitatRisk},
                #{soilProfileName}, #{pestPressureHistory}
            FROM zone_info WHERE zone_id = #{parentZone}::uuid
            """)
    int insert(SubZoneDbo dbo);

    @Update("""
            UPDATE sub_zone SET
                parent_zone_id = (SELECT id FROM zone_info WHERE zone_id = #{parentZone}::uuid), position = #{position}, area_sqft = #{areaSqft},
                surface_habitat_risk = #{surfaceHabitatRisk}, soil_profile_name = #{soilProfileName},
                pest_pressure_history = #{pestPressureHistory}
            WHERE name = #{name}
            """)
    int updateByName(SubZoneDbo dbo);
}
