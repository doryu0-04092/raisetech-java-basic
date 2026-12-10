package com.raisetech.studentmanagement.service;

import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.exception.DuplicateEmailException;
import com.raisetech.studentmanagement.exception.StudentCourseNotFoundException;
import com.raisetech.studentmanagement.exception.StudentIdMismatchException;
import com.raisetech.studentmanagement.exception.StudentNotFoundException;
import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import com.raisetech.studentmanagement.repository.StudentRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 受講生詳細を扱うサービスです。 検索、登録、更新を行います。
 */
// @Component ← @Service はこれに層の意味を足したもの
@Service
public class StudentService {

  private final StudentRepository repository;
  private final StudentDetailConverter converter;

  // @Autowired ← コンストラクタが1つなので省略可
  public StudentService(StudentRepository repository,
      StudentDetailConverter converter) {
    this.repository = repository;
    this.converter = converter;
  }

  /**
   * 受講生詳細の一覧検索です。
   *
   * <p><b>検索条件は引数で受け取りません。</b>年齢や地域での絞り込みは未実装です。
   *
   * <p><b>ただし無条件の全件取得ではありません。</b>SQL側に「削除済みを除く」という
   * 固定の条件が入っています。削除済みは「存在しないもの」として扱うためです
   * （ADR-0020 Q3）。絞り込みの実行はSQL側で、ここでは何も判定していません。
   *
   * @return 受講生詳細一覧（削除済みを除く）
   */
  public List<StudentDetail> searchStudentList() {
    List<Student> students = repository.searchStudentList();
    List<StudentCourse> studentCourses = repository.searchStudentCourseList();
    return converter.convertStudentDetails(students, studentCourses);
  }

  /**
   * 受講生詳細の登録を行います。 受講生と受講生コース情報を個別に登録し、受講生コース情報には
   * 受講生を紐づける値とコース開始日・コース終了日を設定します。
   *
   * <p><b>メールアドレスの重複を先に確認します。</b>
   * 生きている受講生に同じメールアドレスがあれば409になります（ADR-0020 Q13）。
   * 削除済みの受講生のメールアドレスは再利用できます（ADR-0020 Q18）。
   *
   * @param studentDetail 受講生詳細
   * @return 登録した受講生詳細（採番したIDを含む）
   * @throws DuplicateEmailException そのメールアドレスが既に使われている場合
   */
  @Transactional
  public StudentDetail registerStudent(StudentDetail studentDetail) {
    Student student = studentDetail.getStudent();

    verifyEmailIsNotTaken(student.getEmail(), null);

    student.setId(UUID.randomUUID().toString());

    // 登録SQLは is_deleted に false を直書きしている（クライアントの値は使わない）。
    // ここで同じ値を入れておかないと、レスポンスだけが送られた値を映す。
    // 段階7の実測で、isDeleted:true を送るとDBは false・レスポンスは true という
    // 食い違いが出ていた（ADR-0020 Q7）。
    student.setIsDeleted(false);
    repository.registerStudent(student);

    // @NotEmpty（StudentDetail）があるため、API経由では null が来ない。
    // サービス層はコントローラーの検証に依存しない形にしておく。
    if (studentDetail.getStudentCourses() == null) {
      return studentDetail;
    }

    LocalDate startDate = LocalDate.now();

    for (StudentCourse studentCourse : studentDetail.getStudentCourses()) {
      initStudentCourse(studentCourse, student, startDate);
      repository.registerStudentCourse(studentCourse);
    }

    return studentDetail;
  }

  /**
   * 受講生コース情報を登録する際の初期情報を設定します。
   * 同じ登録で作られるコースの開始日をそろえるため、開始日は呼び出し元から受け取ります。
   *
   * @param studentCourse 受講生コース情報
   * @param student 紐づけ先の受講生
   * @param startDate コース開始日
   */
  private void initStudentCourse(StudentCourse studentCourse, Student student,
      LocalDate startDate) {
    studentCourse.setId(UUID.randomUUID().toString());
    studentCourse.setStudentId(student.getId());
    studentCourse.setStartDate(startDate);
    studentCourse.setEndDate(startDate.plusYears(1));
  }

  /**
   * 受講生詳細の検索です。 IDに紐づく受講生と、その受講生のコース情報を取得します。
   *
   * <p><b>削除済みの受講生は見つかりません。</b>存在しないIDを送った場合と同じ扱いで、
   * どちらも404になります（ADR-0020 Q2・Q4）。
   *
   * @param id 受講生ID
   * @return 受講生詳細
   * @throws StudentNotFoundException 該当する受講生がいない場合（削除済みを含む）
   */
  public StudentDetail searchStudent(String id) {
    Student student = repository.searchStudent(id);
    if (student == null) {
      throw new StudentNotFoundException(id);
    }
    List<StudentCourse> studentCourses = repository.searchStudentCourses(student.getId());

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student);
    studentDetail.setStudentCourses(studentCourses);
    return studentDetail;
  }

  /**
   * 受講生詳細の更新を行います。 受講生と受講生コース情報をそれぞれ更新します。
   * 現段階ではキャンセルフラグ（論理削除）の更新もここで行います。
   *
   * <p><b>処理の順序に意味があります。</b>
   * <ol>
   *   <li>リクエスト内部の矛盾を検査する（DBに触らずに分かる。400）</li>
   *   <li>メールアドレスの重複を検査する（DBを読むが書かない。409。ADR-0026）</li>
   *   <li>受講生を更新する（0件なら404）</li>
   *   <li>コース情報を更新する（0件なら404）</li>
   * </ol>
   * 検査を先に全件回すのは、DBを1行も書き換える前に矛盾を弾くためです。
   * ADR-0020 Q8 のコード例は検査と更新を同じループに入れていますが、
   * その形だと先頭のコースを更新した後で2件目の矛盾に気づきます。
   * ロールバックが効くので結果は同じですが、無駄な往復が起きます。
   *
   * <p><b>1と2の順序は取り決めです。</b>
   * 両方に違反するリクエストでは<b>2の判定が実行されない</b>ため、必ず400が返ります。
   * 判断に必要な情報量の順に並べています（ADR-0029）。この順序は
   * {@code StudentServiceTest} の
   * 「他人のコースを指定した場合は…」が固定しています。
   *
   * <p>受講生の更新が0件のときは次の3つがここに入り、404になります。
   * <ul>
   *   <li>存在しないIDを送った（ADR-0020 Q4）</li>
   *   <li>IDを送っていない。{@code WHERE id = NULL} になる（ADR-0020 Q6）</li>
   *   <li>削除済みの受講生を指定した（ADR-0020 Q19）</li>
   * </ul>
   *
   * <p>コースの更新が0件のときは次の2つがここに入り、やはり404になります。
   * <ul>
   *   <li>他人のコースIDを送った（ADR-0020 Q8）</li>
   *   <li>存在しないコースIDを送った（ADR-0020 Q10）</li>
   * </ul>
   *
   * <p><b>論理削除の操作自体はここを通ります。</b> SQLの条件が見るのは更新前の状態なので、
   * {@code isDeleted} を true にする更新は成立します。削除済みにした後は
   * 復活もできません（ADR-0020 Q18）。
   *
   * <p><b>送られなかった項目は現在値が維持されます。</b>
   * 判定はSQLの {@code COALESCE} が行い、ここには分岐がありません（ADR-0009 案C）。
   * 挙動は全置換（PUT）ではなく部分更新（PATCH）に相当します。
   * URLを {@code PATCH /student/{id}} に変える案は ADR-0022 にあります。
   *
   * <p><b>{@code age} を未入力に戻すことはできません。</b>
   * {@code COALESCE} が現在値を維持するためです（ADR-0009 の注意点。受け入れ済み）。
   *
   * @param studentDetail 受講生詳細
   * @throws StudentIdMismatchException リクエスト内で受講生IDが食い違っている場合
   * @throws DuplicateEmailException そのメールアドレスが他の受講生に使われている場合
   * @throws StudentNotFoundException 更新対象の受講生がいない場合（削除済みを含む）
   * @throws StudentCourseNotFoundException 更新対象のコース情報がその受講生のものとして
   *     存在しない場合
   */
  @Transactional
  public void updateStudent(StudentDetail studentDetail) {
    Student student = studentDetail.getStudent();
    List<StudentCourse> studentCourses = studentDetail.getStudentCourses();

    verifyCoursesBelongTo(studentCourses, student.getId());
    verifyEmailIsNotTaken(student.getEmail(), student.getId());

    if (repository.updateStudent(student) == 0) {
      throw new StudentNotFoundException(student.getId());
    }

    // @NotEmpty（StudentDetail）があるため、API経由では null が来ない。
    // サービス層はコントローラーの検証に依存しない形にしておく。
    if (studentCourses == null) {
      return;
    }

    for (StudentCourse studentCourse : studentCourses) {
      studentCourse.setStudentId(student.getId());
      if (repository.updateStudentCourse(studentCourse) == 0) {
        throw new StudentCourseNotFoundException(studentCourse.getId(), student.getId());
      }
    }
  }

  /**
   * コース情報の {@code studentId} が親の受講生IDと食い違っていないかを検査します。
   *
   * <p><b>DBを見ずに分かる矛盾だけを扱います。</b>
   * そのコースが実在するかどうかはここでは判定しません（SQLの更新件数で分かります）。
   *
   * <p>{@code studentId} が送られてこなかった場合は矛盾ではないため通します。
   * 呼び出し元が親のIDで埋めます。登録時にサーバーが採番する項目なので、
   * クライアントが知らなくても正常です（ADR-0020 Q7）。
   *
   * <p><b>親の {@code student.id} が null の場合は検査しません。</b>
   * 検査すると、コース側に {@code studentId} が入っていれば400、入っていなければ404となり、
   * IDを省略したときの応答が無関係な項目に左右されます。ADR-0020 Q6 は
   * 「IDの省略は404」と決めているため、そちらに寄せます。
   * 本来400が正しいという点はQ6自身に記録済みで、ADR-0021 で {@code id} を
   * パス変数に移したときに400へ変わります。
   *
   * @param studentCourses 受講生のコース情報。null可
   * @param studentId 親の受講生ID。null の場合は検査せず通す
   * @throws StudentIdMismatchException 食い違いが1件でもあった場合
   */
  private void verifyCoursesBelongTo(List<StudentCourse> studentCourses, String studentId) {
    if (studentCourses == null || studentId == null) {
      return;
    }

    for (StudentCourse studentCourse : studentCourses) {
      String sentStudentId = studentCourse.getStudentId();
      if (sentStudentId != null && !sentStudentId.equals(studentId)) {
        throw new StudentIdMismatchException(studentCourse.getId(), studentId, sentStudentId);
      }
    }
  }

  /**
   * そのメールアドレスが他の生きている受講生に使われていないかを検査します。
   *
   * <p><b>これは安全装置ではありません。</b>
   * 数えてから書き込むまでの間に別のリクエストが入ると、両方が「0件」を見て
   * 両方とも書き込みに進みます（check-then-act）。この隙間はアプリ側では塞げません。
   * 最後の砦はDBの一意制約で、ここは通常のケースで分かりやすい409を返すためのものです
   * （ADR-0020 Q13）。
   *
   * <p><b>削除済みの受講生は数えません。</b>
   * リポジトリのSQLが生成列 {@code email_key} を引いており、削除済みの行はIDが混ざるため
   * 素のメールアドレスと一致しません（ADR-0026）。
   * <b>DBの一意制約も同じ {@code email_key} に張ってあるので、判定基準が同じ列で一致します。</b>
   *
   * @param email 調べるメールアドレス。null の場合は検査しません
   * @param excludeId 数から除くID。更新時は自分自身を除くため自分のIDを渡し、
   *     登録時は null を渡します
   * @throws DuplicateEmailException 他の生きている受講生に使われている場合
   */
  private void verifyEmailIsNotTaken(String email, String excludeId) {
    if (email == null) {
      return;
    }

    if (repository.countLivingStudentsByEmail(email, excludeId) > 0) {
      throw new DuplicateEmailException(email);
    }
  }
}
