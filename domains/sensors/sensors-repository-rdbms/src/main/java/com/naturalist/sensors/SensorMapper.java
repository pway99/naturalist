package com.naturalist.sensors;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/**
 * MyBatis mapper for the {@code sensor} table. Snake_case columns auto-map to the DBO's camelCase fields; identity
 * at the port is the slug; {@code id} is the DB-generated identity. {@code selectByZoneNames} is one {@code IN}
 * select over every wanted zone.
 */
@Mapper
interface SensorMapper {

    String COLUMNS = """
            id, name, model, zone_name, sub_zone_name, depth_inches, installed_date, last_relocated_date,
            custom_calibration_mode, ad_value_at_zero_moisture, ad_value_at_saturation, notes
            """;

    @Select("SELECT " + COLUMNS + " FROM sensor WHERE name = #{name}")
    SensorDbo selectByName(String name);

    @Select("""
            <script>
            SELECT id, name, model, zone_name, sub_zone_name, depth_inches, installed_date, last_relocated_date,
                   custom_calibration_mode, ad_value_at_zero_moisture, ad_value_at_saturation, notes
            FROM sensor WHERE name IN
            <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>
            </script>
            """)
    List<SensorDbo> selectByNameSet(@Param("names") Collection<String> names);

    @Select("""
            <script>
            SELECT id, name, model, zone_name, sub_zone_name, depth_inches, installed_date, last_relocated_date,
                   custom_calibration_mode, ad_value_at_zero_moisture, ad_value_at_saturation, notes
            FROM sensor WHERE zone_name IN
            <foreach item='z' collection='zoneNames' open='(' separator=',' close=')'>#{z}</foreach>
            ORDER BY name
            </script>
            """)
    List<SensorDbo> selectByZoneNames(@Param("zoneNames") Collection<String> zoneNames);

    @Select("SELECT " + COLUMNS + " FROM sensor ORDER BY name LIMIT #{limit} OFFSET #{offset}")
    List<SensorDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM sensor ORDER BY name OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Insert("""
            INSERT INTO sensor (name, model, zone_name, sub_zone_name, depth_inches, installed_date,
                last_relocated_date, custom_calibration_mode, ad_value_at_zero_moisture, ad_value_at_saturation, notes)
            VALUES (#{name}, #{model}, #{zoneName}, #{subZoneName}, #{depthInches}, #{installedDate},
                #{lastRelocatedDate}, #{customCalibrationMode}, #{adValueAtZeroMoisture}, #{adValueAtSaturation}, #{notes})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    void insert(SensorDbo dbo);

    @Update("""
            UPDATE sensor SET
                model = #{model}, zone_name = #{zoneName}, sub_zone_name = #{subZoneName},
                depth_inches = #{depthInches}, installed_date = #{installedDate},
                last_relocated_date = #{lastRelocatedDate}, custom_calibration_mode = #{customCalibrationMode},
                ad_value_at_zero_moisture = #{adValueAtZeroMoisture}, ad_value_at_saturation = #{adValueAtSaturation},
                notes = #{notes}
            WHERE name = #{name}
            """)
    int updateByName(SensorDbo dbo);
}
