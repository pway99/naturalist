package com.naturalist.photos;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/**
 * MyBatis mapper for the {@code photo} table. The uuid id travels as text with a {@code ::uuid} cast.
 */
@Mapper
interface PhotoMapper {

    String COLUMNS = "id, owner_name, added_on, file_name, visibility";

    @Select("SELECT " + COLUMNS + " FROM photo WHERE id = #{id}::uuid")
    PhotoDbo selectById(String id);

    @Select("""
            <script>
            SELECT id, owner_name, added_on, file_name, visibility
            FROM photo
            WHERE id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    List<PhotoDbo> selectByIdSet(@Param("ids") Collection<String> ids);

    @Select("SELECT " + COLUMNS + " FROM photo ORDER BY id LIMIT #{limit} OFFSET #{offset}")
    List<PhotoDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM photo ORDER BY id OFFSET #{skip} LIMIT #{window}
            ) t
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Insert("""
            INSERT INTO photo (id, owner_name, added_on, file_name, visibility)
            VALUES (#{id}::uuid, #{ownerName}, #{addedOn}, #{fileName}, #{visibility})
            """)
    int insert(PhotoDbo dbo);

    @Update("""
            UPDATE photo SET
                owner_name = #{ownerName}, added_on = #{addedOn}, file_name = #{fileName}, visibility = #{visibility}
            WHERE id = #{id}::uuid
            """)
    int updateById(PhotoDbo dbo);

    @Delete("DELETE FROM photo WHERE id = #{id}::uuid")
    void deleteById(String id);

    @Delete("""
            <script>
            DELETE FROM photo
            WHERE id IN
            <foreach item='x' collection='ids' open='(' separator=',' close=')'>#{x}::uuid</foreach>
            </script>
            """)
    void deleteByIdSet(@Param("ids") Collection<String> ids);
}
