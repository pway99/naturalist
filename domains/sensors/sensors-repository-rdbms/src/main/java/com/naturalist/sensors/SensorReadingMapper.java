package com.naturalist.sensors;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

/**
 * MyBatis mapper for the {@code sensor_reading} table. The uuid {@code id} travels as text with a {@code ::uuid}
 * cast. The sensor is a real foreign key on {@code sensor(id)}: reads JOIN it to project the sensor's name, writes
 * nested-select the id from the name (zero rows when the sensor is absent). {@code selectByZoneNamesBetween} is
 * one select over every wanted zone and the window, served by the {@code (zone_name, recorded_at)} index.
 */
@Mapper
interface SensorReadingMapper {

    String COLUMNS = """
            r.id, s.name AS sensor_name, r.zone_name, r.sub_zone_name, r.recorded_at, r.ad_value,
            r.moisture_percent, r.ec_ds_per_meter, r.temperature_celsius, r.notes
            """;
    String FROM = " FROM sensor_reading r JOIN sensor s ON s.id = r.sensor_id ";

    @Select("SELECT " + COLUMNS + FROM + "WHERE r.id = #{id}::uuid")
    SensorReadingDbo selectById(String id);

    @Select("""
            <script>
            SELECT r.id, s.name AS sensor_name, r.zone_name, r.sub_zone_name, r.recorded_at, r.ad_value,
                   r.moisture_percent, r.ec_ds_per_meter, r.temperature_celsius, r.notes
            FROM sensor_reading r JOIN sensor s ON s.id = r.sensor_id
            WHERE r.id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    List<SensorReadingDbo> selectByIdSet(@Param("ids") Collection<String> ids);

    @Select("""
            <script>
            SELECT r.id, s.name AS sensor_name, r.zone_name, r.sub_zone_name, r.recorded_at, r.ad_value,
                   r.moisture_percent, r.ec_ds_per_meter, r.temperature_celsius, r.notes
            FROM sensor_reading r JOIN sensor s ON s.id = r.sensor_id
            WHERE r.zone_name IN
            <foreach item='z' collection='zoneNames' open='(' separator=',' close=')'>#{z}</foreach>
            AND r.recorded_at BETWEEN #{from} AND #{to}
            ORDER BY r.recorded_at, r.id
            </script>
            """)
    List<SensorReadingDbo> selectByZoneNamesBetween(@Param("zoneNames") Collection<String> zoneNames,
                                                    @Param("from") Instant from, @Param("to") Instant to);

    @Select("SELECT " + COLUMNS + FROM + "ORDER BY r.id LIMIT #{limit} OFFSET #{offset}")
    List<SensorReadingDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM sensor_reading ORDER BY id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Insert("""
            INSERT INTO sensor_reading (id, sensor_id, zone_name, sub_zone_name, recorded_at, ad_value,
                moisture_percent, ec_ds_per_meter, temperature_celsius, notes)
            SELECT #{id}::uuid, id, #{zoneName}, #{subZoneName}, #{recordedAt}, #{adValue},
                #{moisturePercent}, #{ecDsPerMeter}, #{temperatureCelsius}, #{notes}
            FROM sensor WHERE name = #{sensorName}
            """)
    int insert(SensorReadingDbo dbo);

    @Update("""
            UPDATE sensor_reading SET
                sensor_id = (SELECT id FROM sensor WHERE name = #{sensorName}), zone_name = #{zoneName},
                sub_zone_name = #{subZoneName}, recorded_at = #{recordedAt}, ad_value = #{adValue},
                moisture_percent = #{moisturePercent}, ec_ds_per_meter = #{ecDsPerMeter},
                temperature_celsius = #{temperatureCelsius}, notes = #{notes}
            WHERE id = #{id}::uuid
            """)
    int updateById(SensorReadingDbo dbo);
}
