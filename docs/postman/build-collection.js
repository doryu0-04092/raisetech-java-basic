const fs = require('fs');

const OUT = process.argv[2];

const url = (p) => ({ raw: '{{baseUrl}}/' + p.join('/'), host: ['{{baseUrl}}'], path: p });
const json = (o) => ({ mode: 'raw', raw: JSON.stringify(o, null, 2), options: { raw: { language: 'json' } } });
const CT = [{ key: 'Content-Type', value: 'application/json; charset=UTF-8' }];

const suzuki = {
  student: {
    id: '{{studentId}}',
    name: '鈴木 花子',
    kanaName: 'スズキ ハナコ',
    nickname: 'ハナ',
    email: 'suzuki@example.com',
    area: '大阪府大阪市',
    age: 35,
    gender: '女性',
    remark: '動画33の課題：RequestBodyでJSON更新',
    isDeleted: false
  },
  studentCourses: [
    { id: '{{course3Id}}', studentId: '{{studentId}}', courseName: 'Javaコース' }
  ]
};

const suzukiNoFlag = JSON.parse(JSON.stringify(suzuki));
delete suzukiNoFlag.student.isDeleted;

const collection = {
  info: {
    _postman_id: 'b2c7e41a-9d55-4e18-9c33-5a1f0e7d2a11',
    name: '受講生管理システム (REST化後)',
    description: [
      '動画34までのREST化を適用した後のエンドポイント一式。',
      '',
      '【コードとの対応】',
      '  GET  /studentList      → StudentController#getStudentList',
      '  GET  /student/{id}     → StudentController#getStudent',
      '  POST /registerStudent  → StudentController#registerStudent',
      '  POST /updateStudent    → StudentController#updateStudent',
      '',
      'このファイルは自動生成ではなく、コードから手で同期している。',
      'コントローラーのURL・HTTPメソッド・JSONの形を変えたら、',
      '同じコミットでこのファイルも直すこと。',
      '',
      '07と08は既知の未対応事項の再現用。',
      '対応方針は docs/adr/0009-partial-update-handling.md。'
    ].join('\n'),
    schema: 'https://schema.getpostman.com/json/collection/v2.1.0/collection.json'
  },
  variable: [
    { key: 'baseUrl', value: 'http://localhost:8080' },
    { key: 'studentId', value: '3f2504e0-4f89-41d3-9a0c-0305e82c3302' },
    { key: 'course3Id', value: '7f8a9b0c-1d2e-4f30-8a1b-000000000003' }
  ],
  item: [
    {
      name: '01 受講生一覧検索 (GET /studentList)',
      request: {
        method: 'GET',
        header: [],
        url: url(['studentList']),
        description: [
          '期待: 200 / Content-Type: application/json',
          '',
          'StudentDetail の配列が返る。',
          'student と studentCourses が並ぶ構造を Body タブで確認する。',
          'キャンセル（論理削除）済みの受講生も含まれる。'
        ].join('\n')
      },
      response: []
    },
    {
      name: '02 受講生単一検索 (GET /student/{id})',
      request: {
        method: 'GET',
        header: [],
        url: url(['student', '{{studentId}}']),
        description: [
          '期待: 200 / StudentDetail 1件',
          '',
          'URLが /updateStudent?id=... から /student/{id} に変わった。',
          'クエリパラメータ(@RequestParam)からパス変数(@PathVariable)への移行。',
          '値はURLのパスに入るので Params のクエリ欄には現れない。',
          '別の受講生を取りたいときはコレクション変数 studentId を書き換える。'
        ].join('\n')
      },
      response: []
    },
    {
      name: '03 受講生更新 (POST /updateStudent) ★動画33の課題',
      request: {
        method: 'POST',
        header: CT,
        url: url(['updateStudent']),
        body: json(suzuki),
        description: [
          '★これが動画33の課題。',
          '期待: 200 / ボディに「更新処理が成功しました。」',
          '',
          '@RequestBody がボディのJSONを Jackson で StudentDetail に変換する。',
          '',
          '【このボディはDBの現在値と同じ値にしてある】',
          '何度実行しても内容が変わらないので、繰り返し実行してよい。',
          '値を書き換えて実行するとDBもその値に変わるので注意。',
          '',
          '【id について】',
          'id を省略しても失敗はしない。SQLが WHERE id = NULL になって0件更新になり、',
          'それでも 200 と成功メッセージが返る。',
          '更新されたかどうかはレスポンスから判断できない。'
        ].join('\n')
      },
      response: []
    },
    {
      name: '04 受講生登録 (POST /registerStudent)',
      request: {
        method: 'POST',
        header: CT,
        url: url(['registerStudent']),
        body: json({
          student: {
            name: 'REST 登録テスト',
            kanaName: 'レスト トウロクテスト',
            nickname: 'レストくん',
            email: 'rest-test@example.com',
            area: '北海道札幌市',
            age: 20,
            gender: 'その他',
            remark: 'REST化の登録確認'
          },
          studentCourses: [{ courseName: 'Javaコース' }]
        }),
        description: [
          '期待: 200 / 登録された StudentDetail が丸ごと返る',
          '',
          '以前はメッセージ文字列だったが、採番されたUUIDを知るため',
          '登録結果そのものを返す形に変更した。',
          '',
          'レスポンスで次の4つがサーバー側で埋まっていることを確認する。',
          '  student.id                  UUID（Serviceが採番）',
          '  studentCourses[].id         UUID（Serviceが採番）',
          '  studentCourses[].startDate  実行時刻',
          '  studentCourses[].endDate    実行時刻の1年後',
          '',
          '【送っていない項目】',
          'id       送ってもサーバー側で上書きされる。',
          'isDeleted INSERT文が false を直接書いているため、送っても無視される。',
          '',
          '【注意】実行するたびに受講生が1件増える。確認が済んだら削除すること。'
        ].join('\n')
      },
      response: []
    },
    {
      name: '05 更新をフォーム形式で送る → 415',
      request: {
        method: 'POST',
        header: [{ key: 'Content-Type', value: 'application/x-www-form-urlencoded' }],
        url: url(['updateStudent']),
        body: {
          mode: 'urlencoded',
          urlencoded: [
            { key: 'student.id', value: '{{studentId}}' },
            { key: 'student.name', value: '鈴木 花子' }
          ]
        },
        description: [
          '期待: 415 Unsupported Media Type',
          '',
          '動画33 35:30「フォームデータはダメです」の再現。',
          '@RequestBody は application/json しか受け付けない。',
          'REST化前はこの形式が正解だったので、何が変わったかを対比で確認する用。',
          'ボディを読む前に Content-Type で弾かれるため、中身が何でも結果は同じ。',
          'DBは変更されない。'
        ].join('\n')
      },
      response: []
    },
    {
      name: '06 削除した新規登録フォーム (GET /newStudent) → 404',
      request: {
        method: 'GET',
        header: [],
        url: url(['newStudent']),
        description: [
          '期待: 404 Not Found',
          '',
          '空のフォームを描画するだけの入口だったため、',
          '画面を返さなくなった時点で削除した。',
          '入力欄の初期表示はフロントエンド側の責務になる。',
          '',
          '【比較】旧URL GET /updateStudent?id=xxx は 404 ではなく 405 Method Not Allowed。',
          'パス自体はPOST用に残っているため。'
        ].join('\n')
      },
      response: []
    },
    {
      name: '07 存在しないIDで単一検索 → 500【既知の不具合】',
      request: {
        method: 'GET',
        header: [],
        url: url(['student', 'no-such-id']),
        description: [
          '期待: 500（本来は 404 であるべき）',
          '',
          'StudentService#searchStudent が repository の戻り値 null を確認せずに',
          'student.getId() を呼ぶため NullPointerException になる。',
          '@ControllerAdvice も無いので、そのまま500が返る。',
          '',
          'DBは変更されないので実行して問題ない。',
          '対応方針: docs/adr/0009-partial-update-handling.md'
        ].join('\n')
      },
      response: []
    },
    {
      name: '08 isDeleted を省略して更新 → 500【既知の不具合】',
      request: {
        method: 'POST',
        header: CT,
        url: url(['updateStudent']),
        body: json(suzukiNoFlag),
        description: [
          '期待: 500（本来は 400 Bad Request であるべき）',
          '',
          '03のボディから isDeleted だけを抜いたもの。',
          'is_deleted は NOT NULL なので、NULL で上書きしようとしてDBが拒否する。',
          'アプリ側が何も検証していないため、DBのエラーがそのまま500になる。',
          '',
          '@Transactional によりUPDATEはロールバックされるのでDBは変わらない。',
          '実行して問題ない。',
          '',
          '【より深刻なケース】',
          'nickname や area のような NULL 許容の列を省略した場合は 200 が返り、',
          'その列の値が静かに消える。エラーにならないぶん気づけない。',
          'DBを壊すためこのコレクションには入れていない。',
          '',
          '対応方針: docs/adr/0009-partial-update-handling.md'
        ].join('\n')
      },
      response: []
    }
  ]
};

fs.writeFileSync(OUT, JSON.stringify(collection, null, 2) + '\n');
console.log('requests: ' + collection.item.length);
