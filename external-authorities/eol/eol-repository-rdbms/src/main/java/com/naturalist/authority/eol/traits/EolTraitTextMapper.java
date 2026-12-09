package com.naturalist.authority.eol.traits;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;

/**
 * MyBatis mapper for the six text tables of {@code eol_traits}: one insert per table, each generating the row's id.
 * Nothing looks a text up by value, so there is no select here.
 */
@Mapper
interface EolTraitTextMapper {

    @Insert("INSERT INTO eol_traits.source (text) VALUES (#{text})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertSource(EolTraitText row);

    @Insert("INSERT INTO eol_traits.citation (text) VALUES (#{text})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertCitation(EolTraitText row);

    @Insert("INSERT INTO eol_traits.remark (text) VALUES (#{text})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertRemark(EolTraitText row);

    @Insert("INSERT INTO eol_traits.method (text) VALUES (#{text})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertMethod(EolTraitText row);

    @Insert("INSERT INTO eol_traits.subject_name (text) VALUES (#{text})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertSubjectName(EolTraitText row);

    @Insert("INSERT INTO eol_traits.literal (text) VALUES (#{text})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertLiteral(EolTraitText row);
}
