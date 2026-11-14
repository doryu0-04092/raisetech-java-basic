package com.raisetech.studentmanagement.domain;

import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 受講生1人と、その受講生のコース情報をまとめたオブジェクト。
 */
@Getter
@Setter
public class StudentDetail {

  private Student student;

  private List<StudentCourse> studentCourses;
}
