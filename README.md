# WheelPlayer

**ホイールを回して曲を選ぶ、子どものための音楽プレーヤー。中身は Android スマホ、鳴らすのは Rockbox。**

好きな CD を取り込んで、自分だけのプレーヤーに入れ、ポケットに入れて持ち歩く。かつて iPod がくれたその体験を、子どもにも渡したい。手元にあるのは、手ごろな値段で買える Android スマホ1台です。

けれど、スマホはそのままでは音楽プレーヤーになりません。ブラウザも動画もゲームも入っていて、通知が鳴り、設定も変えられてしまいます。ふつうの音楽アプリはストリーミングと大人の指を前提に作られていて、取り込んだだけの MP3 では、一覧が「Track01」と「♪」で埋まります。イヤホンを挿した瞬間の大音量や、ポケットの中での誤操作にも、だれも気を配ってくれません。

では、スマホ1台を、余計なことは何もできないのに、手に持つと楽しい「自分の音楽プレーヤー」に変えられないでしょうか。

WheelPlayer は、その答えとして作りました。電源を入れるとプレーヤーだけが立ち上がり、ほかのアプリには行けません。画面の下のホイールを回すと、指先に小さく「カチッ」と返ってきます。曲名もジャケットも歌詞も、アルバムを選んで進めるだけでそろいます。

### 手ざわりは iPod
- **回して選ぶクリックホイール**: 15° ごとに1刻み。刻むたびに、7〜12ms の短い振動と小さなクリック音が返ります。速く回し続けると一覧が加速し、画面の真ん中に頭文字が大きく出ます。1000 曲の試験でも、90% のコマが 13ms 以内で描けました。
- **ジャケットに染まる再生画面**: 再生画面だけは iPod の枠を外した全画面で、ジャケットを画面の端から端まで大きく出します（止めると少し縮みます）。背景は画面全体がジャケットの色をもとにしたグラデーションです。ホイールを隠す設定のときは、下の帯に再生・一時停止のボタンが加わり、再生中の帯は出しません。真ん中を押すか、ジャケットをタップすると歌詞に切り替わり、曲に合わせて流れます。行をタップすると、その時刻へ飛びます。音量は、ホイールでも画面のバーでも変えられます。曲名・アーティストの下の行の右端には、音に合わせて動く細かいバー（48本）があります。タップすると、バーだけの画面（96本、20 Hz〜20 kHz、後ろに周波数の目盛り）に切り替わり、なめらかに動きます。どこかをタップするか MENU で戻ります。
- **タッチだけでも使える**: Settings の「Click Wheel」を Off にすると、ホイールを隠して画面を広く使えます。行はタップで選び、右へなぞると1つ上に戻ります（再生画面では左端から）。ホイールの代わりに「‹ MENU」「◀◀」「▶▶」の帯が出ます。
- **横にすると置き時計**: Settings の「Landscape」を Bars か Timer にすると、横にしたとき左に時刻と日付、右に音のバー（Bars）か勉強用のタイマー（Timer）が出ます。タイマーは −5・+5 で長さ（初めは25分）を決めて Start、0 になるとブルブルと知らせます。横の画面を出している間は画面が消えません。Off（初めの値）なら横にしても縦のままです。
- **目覚まし**: Settings → Alarm で時刻（▲▼。押し続けると続けて変わる）、On/Off、繰り返し（Every Day・Weekdays・Once）、曲を決めます。曲は初めはお気に入りを混ぜて。曲・アルバム・プレイリストを長押しして「Use for Alarm」を選ぶと、それで起こします。小さな音で始まって1分かけて大きくなり、画面に「Snooze · 9 min」と「Stop」が出ます。だれも触らなければ15分で止まります。
- **自動停止（Sleep Timer）**: Settings → Sleep Timer を押すたびに 15・30・45・60・90 分・Off。時間が来ると30秒かけて音を小さくしてから止まり、音量は元に戻ります。聴きながら寝てしまっても大丈夫です。
- **CD の取り込み（3.0.0、作りかけ・`v3` ブランチ）**: USB の CD ドライブをつなぐとトップに「CD」。CD を読むと曲名とジャケットを MusicBrainz（Disc ID）で調べ、「Import CD」で `Music/アーティスト/アルバム/01 曲名.flac` に取り込む。XLD・EAC と同じやり方で確かめる: ドライブの読み取り位置のずれ（オフセット）を AccurateRip で見つけて直し（ドライブごとに覚える）、1回目の読みが AccurateRip に載っていれば「accurate」。載っていなければもう一度読んで比べ（Test & Copy）、違えば3回目を読んでセクターごとに多数決。読む前に離れたところを読んでドライブのキャッシュを追い出す。FLAC は読み戻して、読んだ音と1バイトも違わないか確かめる。アルバムのフォルダに取り込みの記録（`アルバム名.log`：ドライブ・オフセット・曲ごとの CRC32 と AccurateRip の値・結果）を置く。実機と本物の CD ではまだ試していない。2.0.0 の最後（versionCode 97）はタグ `wheelplayer-2.0.0-97`
- **探しやすい入口**: Artists、Albums（ジャケットを2列で並べる）、Favorites（♥）、Most Played、Recently Played。Folders は、カードの `Music` の中を実際のフォルダの並びのまま、フォルダ名の一覧で出します。Folders の中の曲やフォルダは、長押しの「Move…」で別のフォルダへ移せます（移す先をホイールで選んで「Move Here」。「New Folder…」で新しく作ることもできます）。フォルダは「Merge Contents Here」で中身だけをまとめられるので、「Strokes」と「The Strokes」のように少し違う名前で2つできたアーティストやアルバムを1つにできます。同じ名前のファイルがすでにあれば、上書きせずに元の場所に残します。空になった元のフォルダは消します。プレイリストの中の場所とお気に入りのフォルダは新しい場所に書き換わり、聴いた回数と曲のお気に入りも引き継がれます。
- **聴いた回数**: 曲を長押しすると、メニューの上に聴いた回数（「Played 12 times」）。トップの **Play History** では、日ごとの回数を GitHub の草のように色の濃さで並べたカレンダー（横に月〜日、下へ週）。ホイールで1日ずつ動き、下に選んだ日の回数と、その月・その年の合計。真ん中（または選んだマスをもう一度タップ）で、その日に聴いた曲目を多く聴いた順に出し、選ぶと鳴らせる。あとで名前を変えた・消した曲も、聴いたときの曲名で記録に残る（薄く「File not found」、鳴らせないだけ）。記録は年ごとのファイル（回数は `plays-2026.csv`、曲目は `songs-2026.tsv`）にして消さずに持ち続け、本体の中とカードの `Music/.wheelplayer/` の両方に書く（アプリを入れ直しても、端末を替えても、カードから戻る）。
- **自分のプレイリスト**: 曲やアルバムを長押しして「Add to Playlist…」。ジャケットの並んだ一覧で ○ を付ければ、いくつものプレイリストにまとめて足せます。並べ替え、名前の変更もホイールでできます。ファイルは Rockbox と同じ `.m3u8` なので、カードを差し替えても、パソコンで開いても使えます。音に合わせて光の布が揺れる Visualizer もあります。

### 音は Rockbox
- 再生には [Sockhop](https://github.com/greenjon/sockhop) を使っています。Rockbox のコーデックと DSP を、Android で動かすプレーヤーです。イコライザーや「聴いた回数」の記録も、Rockbox の仕組みをそのまま使います。
- ストリーミング、アカウント、広告はありません。microSD に入れた曲だけを鳴らします。

### 曲名・ジャケット・歌詞を自動でそろえる
- **Get Song Info**: 曲の音から指紋（Chromaprint）を取り、AcoustID と MusicBrainz に問い合わせてアルバムを決めます。決まったら、曲名・曲番号・ジャケットをタグに書き、歌詞（LRCLIB）を曲の横に保存します。
  - タグが何もない MP3 11 曲のアルバムで試しました。実機で、全曲の曲名・ジャケット・歌詞がそろいました。
- **Get Lyrics**: 長押しのメニュー（アルバムのフォルダ・曲）から、歌詞だけを LRCLIB から取って曲の横に置きます。曲のファイルとタグには触らず、もう歌詞がある曲は飛ばします。曲名・アーティスト・アルバム・長さは、今のタグから。CD の取り込みでも、曲を書き終えたあとに同じように歌詞を取ります（MusicBrainz で分かった CD だけ）。
  - エミュレーターで「Room on Fire」10 曲に試し、10 曲とも時刻つきの歌詞が入り、再生画面に出ました。実機と CD の取り込みでは未確認です。
- **書き込みが安全**: 書き換える前にファイルを退避し、何をするかを記録してから書きます。途中で電源が切れても、次に起動したときに元に戻ります。直前の1回は、Undo で取り消せます。

### 子どもが使っても壊れない
- **ロックダウン**: 端末の管理役アプリ [wheelplayer-admin](https://github.com/Masahiro1216/wheelplayer-admin) が、プレーヤー以外を開けなくします。親は MENU を5秒長押しし、PIN を入れて管理メニューへ入ります。
- **耳を守る音量**: 起動したときと、イヤホンや Bluetooth をつないだり外したりしたときに、音量を最大の4割までに下げます。画面のバーを触っても、いきなり最大にはなりません。
- **ホールドとポケット対策**:
  - 本体の横のボタンを長押しすると、ロック（iPod のホールド）がかかります。
  - 近接センサーで覆われている間は、画面に触っても効きません。覆われたまま3秒たつと、画面を消して眠ります。
- **更新は親の手元で**: 管理メニューの Check for Updates から、新しい版を入れます。新しい版がちゃんと立ち上がったかを確かめる仕組みがあり、前の版に戻すこともできます。

本家 [greenjon/sockhop](https://github.com/greenjon/sockhop) のフォークで、ライセンスは本家と同じ GPL-2.0-or-later です。Rockbox プロジェクトや本家 Sockhop が作ったり保証したりしているものではありません。

## 開発メモ

> **このリポジトリについて（Masahiro1216/sockhop）**
> [greenjon/sockhop](https://github.com/greenjon/sockhop) のフォークで、子ども向けの iPod 風音楽プレーヤー（WheelPlayer）のプレーヤー側。作業は `wheelplayer` ブランチで行う。GPL-2.0-or-later のまま。
>
> - applicationId: `io.github.masahiro1216.wheelplayer`、アプリ名「Music」（画面の文字は英語）。本家の Sockhop と並べて入る
> - リリース署名: 鍵は `~/keys/wheelplayer/`（リポジトリ外）。`key.properties` はそこへのシンボリックリンク。証明書の SHA-256 は `~/keys/wheelplayer/cert-sha256.txt`
> - 本家の取り込み: `git fetch upstream && git merge upstream/main`
> - macOS でのビルド: `android-native/build_rockbox.sh` は macOS でも動く（NDK 29.0.14206865、JDK 17）。そのあと `./gradlew assembleRelease`
>
> | マイルストーン | 状態 |
> |---|---|
> | M0 環境 | エミュレータで再生を確認。実機は未確認 |
> | M1 フォークを整える | applicationId・アプリ名・リリース署名。エミュレータで本家と並べて入ることを確認 |
> | M2 iPod 風の画面 | `app/src/main/java/llm/slop/sockhop/wheel/` に実装。エミュレータと実機（nubia S2、Android 15、1.0.1_U）で確認済み。回し心地・振動・音は Masahiro が触って調整する |
>
> | M3 ロックダウン | 管理役は [wheelplayer-admin](https://github.com/Masahiro1216/wheelplayer-admin)。エミュレータと実機（nubia S2、debug ビルドの管理役）で確認済み。プレーヤー側は、ロックタスクへの参加（`lockTaskMode="if_whitelisted"`）、ロックダウン中は入口で「戻る」を無視、管理メニューからの「音楽フォルダを選び直す」を受ける |
> | M4 更新とロールバック | 中身は管理役（README の「M4」）。プレーヤー側は `wheel/AdminLink.kt`: MediaController がつながったら管理役に `PLAYER_READY` を送る（ヘルスチェック）、管理役だけが呼べる `SettingsBackupProvider`（wheel の設定と `config.cfg` を JSON で出し入れ）、フォルダを選び終わったら `FOLDER_DONE` を送る。試験用に `-PwheelVersionCode=N`（版を上げる）と `-PwheelNoReady`（PLAYER_READY を送らない版）。エミュレータで一通り、実機で更新まで確認済み。ロックダウン中（ロックタスク）は画面下のナビゲーションバー（戻るボタン）を隠す（下端からスワイプしたときや、電源ボタンで画面を戻した直後に一瞬出るが、画面の上に重なるだけで、画面は縮まない。実機で確認、2026-12-12）。真ん中のボタンは押した瞬間に低めの音と振動、離したときは音だけ（`Feedback.centerDown/centerUp`）。振動は iPhone のように短く1発: nubia は強さを変えられず、用意された振動（TICK など）は 33〜60ms と長くてブルッとするので使わず、7〜12ms のパルスにした（部品の振動 PRIMITIVE_CLICK が使える端末ではそちら）。実機の記録で 9〜12ms の振動を確認、手ざわりは人の確認待ち。MENU・前・次・再生は回さずに離したときに軽い「カチッ」（輪に触れた瞬間だと回し始めのたびに鳴るため）。一覧・Settings・テーマ・EQ の行はタップでも選べる。起動したときと出力先が変わったとき（イヤホン・Bluetooth）に、音量が最大の4割を超えていたら4割まで下げる（`SafeVolume.kt`。下げるだけ。画面を点け直しただけでは何もしない）。実機で 150→60 を確認 |
>
> **M2 の中身**（入口は `wheel/WheelActivity`。Sockhop の画面 `MainActivity` は残し、ランチャーからは外した）
> - 再生は Sockhop の `PlaybackService`、フォルダの読み込みは `MusicTree`（SAF）。フォルダが先、曲が後、自然順。入口の1階層だけのフォルダは飛ばす
> - ホイール: 15° で1刻み、中心12%は無視。加速は一覧だけ（`WheelAccel`、v36）: 回す速さで ×1/×2/×4/×8、速く同じ向きに回し続けると1秒ごとにさらに ×2/×4/×8（最大 ×64）、ただし1刻みで一覧の1/25まで（30曲以下は常に1行ずつ）。速く回している間は選んでいる行の頭文字（英字は大文字、数字・記号は #、かな・漢字はその1文字）を画面の中央に大きく出す。エミュレータの300曲で、ゆっくり=1行ずつ、速く回し続ける=約2秒で端まで、頭文字の表示を確認。実機は未確認、MENU 5秒長押しで管理役の `PinActivity` を開く
> - イコライザー: 8種類のプリセットを Rockbox の EQ（`eq filter N`、`eq precut`、`eq enabled`）に書く
> - microSD の抜き差し: 一覧を作り直し「Library updated (N songs)」。抜かれたカードの曲は止める。カードが空のときはデータベースを更新しない（統計を消さないため）
> - 再生中の画面（`NowPlaying.kt`）はスマホの音楽アプリのような形: 背景はジャケットの上半分と下半分の色（白い文字が読める暗さまで下げる。ジャケットがなければテーマの選択色を暗くしたもの）、大きなジャケット（角丸と影。一時停止中は少し小さくなる）、太字の曲名（長ければ流れる）、アーティスト — アルバム（タグがなければ出さない）、細い進み具合のバー、いつも出ている音量のバー（ホイールを回している間は太く白く）。実機で、ジャケットあり・なし、再生中・一時停止、音量を回したときの見た目を確認（2026-12-12、v29）
> - 歌詞（`WheelLyrics.kt`、v32）: 再生中の画面で真ん中を押すと、ジャケットと歌詞を切り替える（曲が変わっても歌詞のまま。歌詞のない曲ではジャケットを出し、真ん中で「No lyrics for this song」）。歌詞がある曲は左上に「LYRICS」。今の行を白く大きくし、上から3分の1あたりに来るように流す。探す場所は、曲と同じフォルダの同じ名前の `.lrc`・`.lrc8`・`.snc`・`.txt`、なければ MP3 の ID3 に埋め込まれた歌詞（SYLT・USLT）。読み取りは Sockhop の `Lrc`（Rockbox の lrcplayer と同じ）。文字コードは BOM、なければ UTF-8 として読めるか、だめなら Shift_JIS。時刻のない歌詞は曲の長さに均等に割り振る。実機で、UTF-8 の .lrc・Shift_JIS の .lrc・.txt が出ること、時刻どおりに今の行が変わること、切り替えと案内を確認。MP3 に埋め込まれた歌詞は未確認（試験用の MP3 がない）。v34 から、歌詞は指でなぞって前後を見られる（その間は全部の行を明るくし、指を離して4秒で今の行に戻る）。時刻つきの歌詞は、行をタップするとその時刻へ飛ぶ。ホイールはこれまでどおり音量。実機で、なぞる・明るくなる・4秒で戻る・タップで飛ぶ（0:00 → 0:16、17秒の行）を確認
> - 立ち上がりのロゴ（`Intro.kt`、v35）: プレーヤーが立ち上がるとき（電源を入れたあと、落ちて立ち直ったとき）に、暗い背景にホイールの絵・「WheelPlayer」・小さく「powered by Rockbox」をふわっと出し、曲目の準備ができてから（少なくとも1.4秒見せて）消える。画面を点け直したときは出さない。ウィンドウの背景も同じ暗い色にして、白い画面が一瞬出ないようにした（Android 12 以降のシステムのスプラッシュも同じ色とホイール）。Rockbox のロゴの絵は使わず文字で書いた。12月と1月だけ、雪を降らせてホイールにサンタの帽子をかぶせ、少し長め（2.4秒）に見せる（v38、実機で確認）。エミュレータと実機（v36）で確認。電源を入れた直後の nubia のロゴ（起動アニメーション）はシステムの中にあり、端末の管理役でも変えられない（root 化が要るので変えない）
> - 聴いた回数とお気に入り（`Favorites.kt`、v40）: Sockhop のデータベース（TagDb）の記録を使う。聴いた回数は Rockbox の playcount（15秒以上聴くか、最後まで行ったら1回。初期値オフの「Gather Runtime Data」を起動時にオンにする）。お気に入りは rating が1以上の曲（付けると10、外すと0）。真ん中を0.7秒長押しすると、再生中の曲か一覧で選んでいる曲をお気に入りに付け外しする。入口に「Favorites」（名前の順）と「Most Played」（回数の多い順に25曲、回数を右に出す）を足した。今のカードにある曲だけ出す。お気に入りの曲には一覧に ♥ を出す。v42 から、再生中の画面の曲名の右に Apple Music のようなハートのボタンを置いた（入っていないと線だけ、入るとピンクで塗り、ぽんと大きくなって戻る。タップで付け外し）。一覧の曲の行を指で長押ししても付け外しできる。v43 から、アルバム（Albums の行）とフォルダもお気に入りに入れられる（`FavoriteAlbums.kt`。曲と同じく真ん中の長押しか、行を指で長押し。アーティストの行は対象外）。データベースに場所がないので、アプリのファイル `wheel-favorite-albums` に「id<TAB>名前」で書く。Favorites の上にアルバム・フォルダ（入れた順、♥ ›）、下に曲を並べる。今のカードにあるものだけ出す。実機で、フォルダを指で長押し・ホイールの長押しで追加、Favorites から開く、を確認データベースが空なら裏で作る。記録は端末の中に残り、カードを抜き差ししてもアプリを更新しても消えない。実機で、付ける・外す・一覧・最後まで聴いて1回・更新しても残る、を確認
> - アーティストごと・アルバムごと（`Catalog.kt`、v41）: 入口に「Artists」「Albums」を足した。曲のタグ（Sockhop のデータベース）から作る。アーティストはアルバムアーティストがあればそれ、なければアーティスト。アルバムはアルバム名とアーティストの組で1つ。アルバムの中はディスク → 曲番号 → ファイル名の順で、選ぶとそのアルバムを順に再生する。タグのない曲は「Unknown Artist」「Unknown Album」にまとめて後ろに置く。今のカードにある曲だけ出す。実機で、タグ付きの MP3 で確認（アーティスト → アルバム → 曲、曲番号の順、再生）。WAV は Rockbox が曲番号を読まないので、ファイル名の順になる（エンジンは変えない）。並びは端末の日本語の照合順で、かな・漢字が英字より前（フォルダの一覧と同じ）
> - ロック（v56、v61 で変更、`Guard.kt`）: 右上の物理ボタン（gpio-keys の KEY_FN → `KEYCODE_FUNCTION`）を 0.7 秒押し続けると掛かり、もう一度で外れる（iPod のホールドの代わり）。短く押しても何もしない。v56〜v60 の ▶❚❚ 長押しはやめた。v61 の実機で、このキーを adb から 1 秒押した形にして、掛かる・ロック中は真ん中が効かない・外れる、を確認。本物のボタンでの確認はまだ。ロック中はホイール・画面・下の帯が効かず、触ると「🔒 Locked · hold ▶❚❚ to unlock」、画面の右上に 🔒。Auto Lock が On（最初から）なら画面が消えるたびに掛かる。音量ボタン・イヤホンのボタンは効く。実機で、画面が消えたら掛かる・ロック中に回す／押す／MENU／画面／帯が効かない・長押しで外れる、を確認
> - ポケット対策（v56〜v58、`Guard.kt`）: Pocket Guard が On（最初から）なら、プレーヤーが画面に出ている間、近接センサーが「近い」と画面を消して（通話中の電話と同じ仕組み）、触っても効かない。近いままが画面の消える時間（端末の設定）＋2秒続いたら、その仕組みを手放してふつうに眠らせる（服が乗りっぱなしのとき、どけただけで画面が点かないように）。実機で、服が乗っている間に画面が消えることは確認。眠らせる動き・ポケットの中で鳴り続けることは未確認
> - ジャケットのメモリ（v63・v64）: ジャケットは長い辺がおよそ 600〜1199 px になるように縮めて読む（前は 900〜1799 px）。上のタイルのジャケットは 720 px まで縮めて、合わせて 48 MB まで覚える（前は全部を元の大きさで覚えていた）。フォルダの cover.jpg などは最後の8枚まで。実機で、3000 px のジャケットのアルバムを40続けて開いて、プレーヤーのメモリがおよそ 293 MB → 197 MB。画面のジャケットはきれいなまま
> - 千曲の試験（2026-12-13、v62〜v64、内部の音楽フォルダ）: 100アルバム・1000曲（ジャケット入り、日本語の曲名を含む）で、立ち上げて覚えていた一覧が出るまで 0.2 秒、カードを確かめ直すのに 2.8 秒。アルバムの一覧を速く回しても 90% のコマが 13 ms 以内。メモリは端末 5.3 GB（空きおよそ 2.9 GB）、プレーヤーはふだん 110〜200 MB。microSD では試していない（刺さっていなかった）
> - ポケットで眠る（v65）: nubia S2 は、近接で画面が消えていて再生していないアプリを凍らせる（実機で確認: 覆われたまま2分たっても、プレーヤーの時計もセンサーも止まっていた。再生を始めると解け、62秒で眠った）。覆われたときに目覚まし（AlarmManager、USE_EXACT_ALARM）も掛けて、凍っていても62秒で眠らせる。目覚ましで解けるかは実機で未確認
> - ポケットで光らない（2026-12-16、`Guard.kt`・`AdminLink.kt`）: 実機の記録（12/15）では、覆って62秒で目覚ましが届き（凍っていても届いた）、近接の仕組みを手放したが、そこで端末が「遠くなった」とみなして画面を点け、さらに1分光ってから眠っていた。手放す前に管理役に `SLEEP` を送って画面を消してもらい（管理役が `lockNow`）、1秒後に手放す。時計と目覚ましの両方から来ても1回だけ。あわせて、覆われた・外れたら、画面をつけておく印をすぐ付け直す（前は5秒ごとの見回りまで待っていて、その間に凍らされると印が残った。エミュレーターでプレーヤーを止めて再現）。エミュレーター（新しい管理役、再起動のあと）で、覆って62秒で眠り、画面は一度も点かず、覆いを外しても点かないこと、短く覆って外すと画面が戻ることを確認。管理役が古いと、前と同じく1分光ってから眠る。実機では未確認（新しい管理役を入れて再起動してから）
> - ポケットは3秒（2026-12-16、`Guard.kt`）: 近接で画面を消す仕組み（PROXIMITY_SCREEN_OFF_WAKE_LOCK）をやめた。前面カメラに手が近づいただけで画面が消えてつらかったため（実機で Masahiro が確認）。いまは、近い間は触っても効かず（前と同じ）、近いままが3秒続いたら管理役に `SLEEP` を送って眠らせる。一瞬手が近づいただけなら画面はそのまま。前の「62秒＋1秒後に手放す」と、画面が消えている時間を数える見回りはなくした。エミュレーター（ロックダウン On、管理役 01583e8）で、1秒覆って外すと画面は点いたまま、覆い続けると3.0秒で眠らせる記録が出て眠り、外しても点かない、覆っている間の中央・MENU は効かず外せば効く、を確認。実機では未確認
> - ジャケットの抜け（2026-12-16、`ArtStore.kt`）: アルバムの一覧ではジャケットが出るのに、アルバムの画面・再生中の画面・下の帯では ♪ になるアルバムがあった（実機で Masahiro が見つけた）。一覧の絵はアルバムごとに本体に覚えた小さい絵で、ほかの画面は曲のファイルの絵（埋め込み か cover.jpg）を読んでいたため。実機の「Is This It」「Room on Fire」は、曲にもフォルダにも絵がない（adb で確認）。一覧の絵は、前に Get Song Info を試した写しから覚えたものが残っている（推測）。曲に絵がなければ、アルバムの小さい絵を使うようにした。エミュレーター（84）で、Room on Fire の画面・再生中・下の帯に絵が出ることを確認。実機では未確認
> - Albums はアルバム名の順（2026-12-17、`Catalog.kt`・`GridLayout.kt`）: 12-16 にアーティストごとの見出しで区切ったが、アルバム名のあいうえお順のほうがよい、アーティストでまとめない、と Masahiro。区切りと見出しをやめ、アルバム名の順（日本語の照合順。ひらがな・カタカナは混ぜて五十音、英字が前、「Unknown Album」は後ろ、同じ名前はアーティストの順）に戻した。ジャケットの下は年からアーティストに戻した。漢字で始まる名前は読みが分からないので、五十音の位置には並ばない（漢字の順になる）。テスト（英字・ひらがな・カタカナの並び、同じ名前、2列の段）・lint・detekt は通った。エミュレーター（89）で、見出しがなくなりジャケットの下がアーティストになるのを確認。エミュレーターにはタグ付きの日本語のアルバムがないので、Android での日本語の並びと実機は未確認
> - 大文字小文字だけの名前の変更（2026-12-17、`SafeRewrite.kt`・`FileNames.kt`）: 実機で「Is This It」に Get Song Info をかけたら、「08 Hard To Explain.mp3」が「08 Hard to Explain (1).mp3」になり、歌詞は「08 Hard to Explain.lrc」のまま名前がずれて出なかった（11曲目も同じ）。SD カード（FAT・exFAT）は大文字小文字を区別しないので、同じ名前とみなして「 (1)」を足すため。大文字小文字だけが違うときは、いったん隠しファイルの名前を経由して付け替え、付いた名前が狙いと違えば失敗にする（途中で止まったら次の起動で元に戻す。途中の名前でも探す）。テスト・lint・detekt は通った。エミュレーター（86、vfat のカード）で、85 では Rename a Song で「Hard To」→「Hard to」が曲も歌詞も「(1)」付きになり、86 では「01 Hard to Explain.wav」「.lrc」のまま、Undo で元の名前と中身（md5 一致）に戻るのを確認。実機では未確認
> - 番号の二重（2026-12-17、`Rename.kt`）: タグのない曲では、Rename a Song の欄にファイル名「01 Hard To Explain」が曲名として入り、そのまま Save すると「01 01 …」になった（エミュレーターで見つけた）。曲名がもう同じ番号で始まっていたら番号を足さない。違う番号（「12 Monkeys」など）は曲名の一部として残す。テストは通った。エミュレーター（86）で「01 Hard to Explain」と入れて「01 Hard to Explain.wav」になるのを確認
> - 歌詞の覚え（2026-12-17、`Memo.kt`・`ArtStore.kt`）: 歌詞を探した結果（「なかった」も）を曲ごとに覚えていて、Get Song Info で歌詞を入れても、その前に鳴らした曲（と先に読んだ次の曲）ではアプリを起動し直すまで出なかった（実機の「Is This It」1・2曲目）。覚えを曲目の指紋と組にして、一覧を読み直して指紋が変わったら忘れる。探している間に変わったら、その結果は覚えない。テストは通った。エミュレーター（86）で、歌詞なしで鳴らす → .lrc を置いてカードを抜き差し → 同じプロセスのまま鳴らすと LYRICS が出るのを確認。実機では未確認
> - 歌詞をタップで（2026-12-18、`NowPlaying.kt`、92）: 実機で、再生画面のジャケットや「LYRICS」の印をタップしても歌詞が出ず、歌詞が出ないと思われた（切り替えはホイールの真ん中だけだった）。ジャケット・「LYRICS」の印をタップしても切り替わるようにし、歌詞の上の小さなジャケットと曲名をタップするとジャケットに戻る。歌詞のない曲では「No lyrics for this song」。テスト・lint・detekt は通った。エミュレーター（92）で、ジャケットのタップで歌詞、曲名のタップで戻る、LYRICS の印で切り替わる、歌詞のない曲で案内、を確認。実機では未確認
> - ホイールを隠す（2026-12-18、`TouchBar.kt`、93）: Settings に「Click Wheel」（初期値 On）。Off にするとホイールを出さず、代わりに高さ 58dp の帯（「‹ MENU」・◀◀・▶▶）を出す。行の選択・決定・テーマ・EQ・歌詞・音量・お気に入り（長押し）は、もとから画面のタップでできる。再生・一時停止は下の帯のボタン。帯の ◀◀・▶▶ は、0.5秒押し続けると離すまで巻き戻し・早送り（ホイールの長押しと同じ。初めの2秒は 0.2 秒ごとに3秒、その後は10秒。2026-12-20、112、Masahiro の希望。エミュレーターで ▶▶ 3.5 秒で 0:03→1:18、◀◀ 1.5 秒で 10 秒戻る、タップは今までどおり次の曲、を確認）。「‹ MENU」を5秒押し続けると管理役（ホイールの MENU と同じ）。音楽フォルダがまだないとき（Setup）は、親が MENU の長押しを使えるようホイールを出す。右へなぞると1つ上に戻る（ホイールが On でも）: 64dp 以上右へ、横の動きが縦より大きいとき。再生中（音量のバー）と名前の入力では、左端（32dp）で触り始めたときだけ。124 から、どの画面でもどこから触り始めても戻る（Masahiro の希望）。横になぞって使う部品（音量のバー・名前の入力）の上で触り始めたときだけ戻らない（`noSwipeBack` が場所を `EdgeSwipe.zones` に入れる。エミュレーターで、再生画面の真ん中からなぞると戻る・音量のバーをなぞると音量が変わって戻らない、を確認）。125 から、なぞっている間は画面が指について右へ動き、下に1つ前の画面が少し左・少し暗く見える（iPhone の戻り方。Masahiro の希望）。幅の 1/3 を超えて離すか、速くはらうと戻り、手前で離すと元の位置へ戻る（`EdgeSwipe.commits`）。縦に動き出したら一覧のスクロールに任せる（`EdgeSwipe.starts`）。エミュレーターで、途中の画面（Albums の下にトップ、再生画面の下にトップ）・短く離すと戻らない・音量のバーでは戻らない、を確認。戻ると決めたら指の動きを横取りするので、なぞった行のタップにはならない（前は真ん中で横になぞると、その行を開いていた）。ロック中・一番上では戻らない。テスト（`TouchBarTest`）・lint・detekt は通った。エミュレーター（93）で、Off にして帯が出る、真ん中・左端からのなぞりで戻る（Settings の上でなぞっても行は開かない）、縦のなぞりは一覧が動くだけ、「‹ MENU」のタップで戻る・5秒で管理役の PIN、再生画面で音量のバーをなぞっても戻らず音量が変わる、◀◀・▶▶ で曲が変わる、を確認。実機では未確認
> - Folders は実際のフォルダの並び（2026-12-18、`WheelLibrary.root`、94）: 前は、曲がなくフォルダが1つの段を何段でも飛ばしていた（実機の `Music › The strokes › 3枚` では、Folders を開くといきなり3枚のジャケットで、`The strokes` の段も出ない。アーティストを2組にすると入口の形が変わる）。題も「Folders」で、アルバムのフォルダが2つ以上ある段はジャケットの並び（Albums と同じ見た目）だった。いまは、題が「Music」で、選んだフォルダの中身をそのまま、フォルダ名の一覧で出し、その下も同じ（アルバムのフォルダを開いたときの、上のジャケットと年・形式の見出しは今までどおり）。段を飛ばすのは、カードそのものを選んで中に `Music` だけがあるときだけ。プレイリストの置き場（`Music/Playlists`、設定で変えていればそこ）は出さない。Albums・Artists のジャケットの並びは変えていない。テスト（`RegressionTest.foldersKeepTheRealLevels`・`foldersHideOnlyThePlaylistFolder`）・lint・detekt は通った。エミュレーター（94）で、Folders が「Music 7」でフォルダ名が7つ（Playlists なし）、RoomM4A を開くと見出しと11曲、Albums はジャケットのまま、を確認。フォルダの中のフォルダ（実機の The strokes）は未確認
> - プレイリストの中の消えた曲（2026-12-18、`playlistPage`・`Playlists.skipMissing`、95）: プレイリスト（`.m3u8`）に書いてあるのにカードにない曲（パソコンで名前を変えた・消した）は、前は一覧で見分けがつかず、選ぶと黙って次の曲へ飛ばされた。いまは、一覧で薄く出し、下に「File not found」。選ぶと鳴らさずに「Can't find this song's file」。ほかの曲を選んだときは、消えた曲を並びに入れずに鳴らし、「Skipping 1 missing song」と出す。カードにあるかは、メモリに持っている木（`WheelLibrary.index`）で調べ、カードは読みに行かない（木をまだ読んでいなければ、今までどおり）。消すのは長押しの「Remove from Playlist」。テスト（`RegressionTest.missingSongsAreLeftOutOfTheQueue`）・lint・detekt は通った。エミュレーター（95）で、3曲のうち1曲がないプレイリストで、薄い行と「File not found」、選んだときの案内、1曲目から鳴らすと「1 of 2」と「Skipping 1 missing song」、次で Reptilia（2 of 2）を確認
> - Folders の移動（2026-12-20、`Mover`、100）: 長押しの「Move…」で、移す先を Folders の一番上から1段ずつ選ぶ（長押しのメニューと同じ部品）。移すのは SAF の `moveDocument`。同じ名前のフォルダがあれば中身をまとめ、同じ名前のファイルは残す（大文字小文字は同じとみなす。カードがそうなので）。移したあとは木を読み直し、開いている Folders の画面をその場で作り直す（入口に戻らない）。Play History の曲目は聴いたときの場所のまま（動かした曲は「File not found」で、記録は残る）。テスト（`MoverTest` 5件）・lint・detekt は通った。エミュレーター（100）で、「あおぞら バンド」を「あおぞらバンド」へ Merge Contents Here → 新しい曲と別のアルバムが入り、同じ名前の1曲は元に残って「Moved. Left 1 file…」、プレイリストの場所も書き換わる、曲を別のアルバムへ Move Here → 一覧がその場で更新、を確認。未確認: 実機、再生中の曲を動かしたとき
> - 聴いた回数と Play History（2026-12-19、`PlayDiary`・`History`、96）: 曲ごとの回数（Rockbox の playcount）は前からあったが、Top 25 Most Played の中でしか見えず、日付の記録はなかった。いまは、回数が1つ増えたとき（`TagDb.trackFinished`）にその日の分も1つ増やす（数え方は曲ごとの回数と同じ: 15秒以上聴いたか、最後まで行って次へ進んだら1回）。日ごとの回数は、この版から貯まる（前の分は日付がないので出せない）。本体とカードを読むときは、同じ日は多い方（足すと倍になるため）。`.` で始まるフォルダなので、Folders や曲の読み込みには出ない。テスト（`PlayHistoryTest` 7件）・lint・detekt は通った。エミュレーター（96）で、カードにだけ置いた記録が入れ直したあとに出ること（9〜12月、計885回）、ホイールで日が動き回数が合うこと、1曲を18秒聴いて次へ進むと今日が「1 play」になり、カードのファイルにも `2026-12-19,1` が書かれること、長押しで「The Strokes · Played once」と出ることを確認。本体の中のファイルは、アプリがデバッグできない作りなので中を見ていない（未確認）。年をまたぐときと、カードが抜かれているときに数えた場合は試していない
> - その日の曲目（2026-12-19、`SongLog`・`openDay`、97）: 回数を数えるときに、カードの中の場所（`/Music/…`）と、そのときの曲名・アーティストも`songs-2026.tsv`（タブ区切り）に残す。曲名を残すので、あとで名前を変えた・消した曲も記録は消えず、一覧では薄く「File not found」で、選ぶと「Can't find this song's file」、長押ししても何も出ない。曲目はこの版から（96 で数えた分は回数だけで、その日を開くと「Songs weren't recorded on this day」）。真ん中で今日へ戻る動きは、曲目を開くのに替えた。テスト（`PlayHistoryTest` 9件）・lint・detekt は通った。エミュレーター（97）で、2曲を17秒ずつ聴くとカードの `songs-2026.tsv` に2行増えること、12/19 を開くと2曲（各「1 time」）、カードにだけ置いた 12/18 の記録（ある曲4回、ない曲2回）が「4 times」と、薄い「Old Name · File not found · 2 times」で出ること、ない曲を選ぶと案内が出ること、長押しで何も出ないこと、ある曲を選ぶと鳴ることを確認
> - 画面で音量（2026-12-17、`VolumeTouch.kt`・`NowPlaying.kt`）: 再生画面の音量のバーを、ホイールのほかに指でも変えられるようにした（Masahiro の希望）。🔈・🔊 のタップとバーのタップ（タップした側へ）は、ホイールの1目盛りと同じ動き（端末に任せる）。なぞると動かした分だけ（バーの幅で最小から最大）、ホイールの目盛りにそろえる。触ったところへは飛ばさない（右端を触っただけで最大になると、イヤホンで危ないため）。触る範囲は縦 32dp。最初の版（87）は1段ずつ動かしていたが、実機（nubia）の音量は 0〜150 でホイールの1目盛りが 10 段なので、タップがほとんど効かず、音量 2 で左端を触ると上がった（実機で確認）。88 で直した。detekt の長さ・複雑さの指摘を避けるため、再生画面の関数を部品に分け、古いベースラインの3行を消した（足してはいない）。テスト・lint・detekt は通った。エミュレーター（88、0〜15）で、6 → 🔊 7 → 🔈 6 → 右端タップ 7 → 左端タップ 6 → 右へなぞる 11 → 左へなぞる 7、ホイールでも今までどおり上下するのを確認。88 は実機（nubia）でも、タップで ±10、なぞって +30（目盛りにそろう）を確認
> - 自分のプレイリスト（2026-12-17、`Playlists.kt`）: Playlists に、自分で作ったプレイリストと「New Playlist…」を足した。曲・アルバムの長押しの「Add to Playlist…」で、足す先を選ぶ画面を開く（Masahiro が見せた音楽アプリの「プレイリストに追加」の形、91）: 行は ○・ジャケット（1曲目のアルバム）・名前で、いくつでも ○ を付けて ✓ でまとめて後ろに足す。上に ✕（やめる）・＋（新しく作ると ○ が付いた状態で戻る）・✓、ホイールでは真ん中で ○ を付け外しし、下の「New Playlist…」「Add to N」の行で同じことができる。もう全部入っているプレイリストには「Added」と出し、入っている曲は足さない。何も選ばずに ✓ なら「Choose a playlist first」。プレイリストの中の曲の長押しで「Remove from Playlist」「Move Up」「Move Down」、プレイリストの行の長押しで「Rename Playlist」「Delete Playlist」（消すのは確かめてから。上が Cancel。曲は消さない）。名前はキーボードで入れる。ファイルは Rockbox と同じ `.m3u8`（UTF-8、1行に1曲、`/Music/…` の場所）で、カードの `Music/Playlists/` に置く（Sockhop の `PlaylistFiles` で読み書き）。Get Song Info・Rename・Undo で曲の名前が変わったら、全部のプレイリストの中の場所も書き換える。大文字小文字だけの名前の変更は、曲と同じく別の名前を経由する。エミュレータ（91）で、選ぶ画面から＋で2つ作る（両方に ○）→ ホイールで片方を外して Add to 1 → 14 曲が片方だけに入る、もう一度開くと入ったほうにジャケットと「Added」、両方に ○ を付けて ✓ で入っていないほうにだけ 14 曲、✕ で何もせず閉じる、を確認。エミュレータ（90、SD カードは vfat）で確かめたこと: 作る、アルバム 14 曲を足す、曲を1つ足す（新しく作りながら）、外す・上へ、そこから鳴らす（「3 of 13」で並びのとおり）、「Drive Mix」→「Drive mix」（「 (1)」が付かない）、Cancel では消えず Delete で消える（曲は残る）、Rename a Song で「Reptilia」→「Reptilia x」→「Reptilia」にするとプレイリストの中も付いてくる、Folders に Playlists のフォルダは出ない。未確認: 実機、日本語の名前の入力（JVM テストでファイル名だけ確認）、パソコンで作った `.m3u`（ISO-8859-1）を鳴らすこと
> - 立ち上がりのロゴ（v66）: 電源を入れてから1回だけ（端末の起動回数で見る。更新で入れ替わったり落ちて立ち直ったりしたときは出さない）。冬のサンタは消えるまで約2秒（前は約3秒）。115 で約5秒に延ばした（短すぎたため。Masahiro の希望）。v62 で入れた献辞の一行はやめた
> - ビジュアライザー（v69）: トップのメニューに「Visualizer」。選ぶと、鳴っている音に合わせて、細い線を束ねた光の布がねじれながら流れる全画面の模様を出す（自分からは出ない。2026-12-15 に、色が回る帯から、暗い青の背景に白い線の布とぼやけた光の玉が漂う落ち着いた見た目に描き直した）。中音で大きく波打って流れが速くなり、低音で布が太り、太鼓の一打で明るくなり、高音で光の玉が増える。音は再生画面のバーと同じ所から取る（マイクの権限は要らない）。画面のどこかに触る・戻る・画面が消えると閉じる（ロック中は触っても閉じない）。出している間は、曲が鳴っていれば画面をつけたまま（止まると5分で消える）。エミュレーターで出る・閉じる・画面をつけたままになるのを確認。描き直した見た目はエミュレーター（ロックダウン中）で確認。実機（76）で曲を鳴らして、波が大きくなり光の玉が増えるのを確認。反応の強さがちょうどよいかは、使ってみての判断
> - 画面をつけておく印（v69）: 画面を離れて戻ったとき（画面を消して点けたとき・管理メニューから戻ったとき）、触ってから5分つけておく印が付かず、端末の設定の1分で消えていた（前からの不具合。エミュレーターで確認）。離れるときに覚えを消して、戻ったら付け直す
> - いちばん上の行（v69）: ロックダウン中は端末の時計や電池の表示が出ず、前面カメラの穴だけが見えていた。行ごと黒く塗って、左に時刻（24時間表記）、右に電池の残り（%と電池の絵。充電中は緑と稲妻、15%以下で充電していなければ赤）を出す。ロックダウンでないときは端末の表示のまま。エミュレーターで確認（ロックダウン中・充電中・12%）。実機（カメラの穴の両脇に収まるか）は未確認
> - 細かいバーとバーだけの画面（2026-12-20、`Spectrum.kt`・`SpectrumScreen.kt`、108）: 再生画面の16本のバー（曲名の下の横長の行）を、曲名の右の 120×34dp に48本で置いた（Masahiro の希望: 3倍に細かく、右に寄せていい比率に）。タップでバーだけの画面（`SpectrumPage`）: 96本、FFT は 4096 点（エンジンが渡せる上限。低い音を細かく分けるため）、上がるときも 40ms で追う（`Spectrum.glide`）、山の印（350ms 残してから落ちる）、下に薄い映り込み。109 で 20 Hz〜20 kHz に広げ（Masahiro の希望。MP3・AAC は 16 kHz 辺りから上を削っていることが多く、そこはほぼ寝たまま）、目盛りを 20・50・100・200・500・1k・2k・5k・10k・20k に増やし、後ろに目盛りの線（1・2・5 は濃く、ほかは薄く）と横の線を引いた。バーは白（テーマの緑が赤いジャケットの背景とぶつかったため。再生画面の小さなバーも全画面では白）。再生画面のジャケットと曲名の間の空きは、曲名の上と下に半分ずつ分けた。110 で、細かいバーを曲名の横からアーティストの行の右端へ移した（Masahiro の希望: 曲名の横はダメ。1行目は曲名とハート、2行目はアーティスト — アルバムと右端にバー、120×28dp）。111 で、さらに3行目（アーティストの下）の右端へ（Masahiro の希望）。バーが FFT の1目盛りより狭い低い音では、両隣の目盛りから按分して、同じ高さが階段のように並ばないようにした。FFT の回転の値は段ごとに1回だけ求めるようにした（4096 点でも毎コマ回せるように）。テスト（`SpectrumTest`）・lint・detekt は通った。エミュレーターで、細かいバー、タップで開く、動く、戻るで閉じるを確認。エミュレーターでは再生画面もバーの画面も 1 コマ 60ms ほど（エミュレーターの描画が遅いため。差はない）。実機（nubia）ではまだ見ていない
> - 横の画面（2026-12-21、`Landscape.kt`、113、Masahiro の希望）: Settings の「Landscape」（Off → Bars → Timer、初期値 Off、キー `landscape`）。Off 以外では向きを本体の傾きに合わせ（`SCREEN_ORIENTATION_SENSOR`。本体の「自動回転」の設定は見ない）、横のときはいつもの画面の代わりに `LandscapeScreen`: 左に時刻（122 からいつも24時間。Masahiro の希望）・日付・再生中の曲名、右に音のバー（バーだけの画面と同じ `SpectrumView`）か勉強用のタイマー（`StudyTimer`: 1〜180分、−5・+5・Start/Pause/Resume・Reset、数字のタップでも Start/Pause、時刻は `elapsedRealtime` なので縦に戻しても進む。0 で振動を3回。振動の設定が Off でも鳴らす）。横の画面を出している間は、鳴っていなくても画面を消さない（`Guard.keepScreenOn` の `clock`。ポケットの中では消す）。ロック中は触っても効かない。ホイールは出さないので、音量は横のボタン。あわせて、Settings の行の数（`SETTINGS_COUNT`）が Click Wheel を足したときに増えておらず、ホイールでは一番下の「Undo Last Change」まで下りられなかったのを直した。テスト（`StudyTimerTest`・`GuardTest`）・lint・detekt は通った。エミュレーターで、Timer で横の画面が出る、1分にして Start → 0:56 → 「Time's up」、横の間は画面をつけたまま（`KEEP_SCREEN_ON`）、Off では横にしても縦のまま、Bars で右にバーが動く、縦に戻すといつもの画面、を確認。114 で、横の画面では一番上の小さい時刻を出さないようにした（ロックダウン中の黒い行。電池は残す。Masahiro の希望）。実機（nubia）では未確認（振動の強さも）
> - バーの縦の目盛り（2026-12-21、`SpectrumScreen.kt`、121、Masahiro の希望）: バーだけの画面と横の画面の右のバーの左に、0・-10・-20・-30・-40・-50（dB）の数字と、10 dB ごとの横の線（0 dB は少し濃く）。バーの高さは前から -60〜0 dB（`Spectrum.RANGE_DB`）なので、線の高さはバーと同じ計算。エミュレーターの横の画面で確認。本体（nubia）の縦のバーだけの画面で、目盛りが左に寄った分だけ幅が狭くなり「10k20k」とくっついたので、123 で、隣とくっつく周波数の数字は出さないようにした（右の 20k から順に残す。縦の画面では 10k が消える）
> - 目覚まし・スヌーズ・自動停止（2026-12-21、`Alarm.kt`・`SleepTimer.kt`、116〜120、Masahiro の希望）: 目覚ましは端末の目覚まし（`AlarmManager.setAlarmClock`、権限は前からある `USE_EXACT_ALARM`）で `WheelActivity` を開かせ（`Alarm.ACTION`）、`setShowWhenLocked`・`setTurnScreenOn` と画面を点けるウェイクロック（10秒）で画面を点けて、`Alarm.ringing` にする。`WheelApp` が、選んだ曲（カードにあるものだけ。なければお気に入りを混ぜて、それもなければ全部から50曲）を、繰り返し All にして鳴らす。音量は 1 から最大の6割まで1分でまっすぐ上げる（`Alarm.rampVolume`。途中で横のボタンで変えたら、そこからは上げない）。Stop・Snooze・15分で一時停止し、音量と繰り返しを鳴る前に戻す。鳴っている間の画面（`AlarmOverlay`）はいちばん上にかぶせるので、ロック中でも押せる。鳴っている間は画面を消さない。スヌーズは9分（`snoozeUntil` を覚えて、次の目覚ましと早いほうを端末に付ける）。Once は鳴ったら Off。立ち上がるたびに付け直す（電源を入れ直したあとも）。設定はキー `alarm*`。自動停止（`SleepTimer`）は Rockbox の sleep timer とは別に、wheel だけで持つ（Rockbox のほうは止めたあとサービスを終わらせるため）。時間は端末の目覚まし（`AlarmManager.setExact` の ELAPSED_REALTIME_WAKEUP。初めは Handler.postAtTime で書き、時計の取り違えで鳴らなかった）。30秒で音量を0まで下げて一時停止、0.7秒あとに音量を戻す。画面が消えている間は controller を外している（onStop）ので、鳴っているかは `AudioManager.isMusicActive`、止めるのは一時停止のキー（`dispatchMediaKeyEvent`）で。横の画面の時計の下に「⏰ 7:00」「☾ 12 min」。Settings は Repeat の下に Alarm・Sleep Timer を足した（行は15）。テスト（`AlarmTest`）・lint・detekt は通った。エミュレーターで、11:55 に合わせて画面を消す → 11:55 に画面が点いて鳴る、音量が 2 → 3 → 約1分で 9（エミュレーターは最大15なので、その6割）、Snooze で一時停止・音量が元の6に戻る・12:05 に付け直し、12:05 にもう一度鳴って Stop で一時停止・音量が戻る・次は翌日 11:55、Off で端末の目覚ましが消える、を確認。自動停止は、画面を消して494曲を鳴らし 15 分 → 音量が 6 から 30 秒で 1 まで下がって一時停止、音量は 6 に戻る、を確認（120）。実機（nubia）では未確認（本体の最大音量・スピーカーの大きさ）。
> - 再生中の印（v70）: 一覧で今の曲の左に、小さな4本のバー（Apple Music の再生中の印のように）。鳴っている音に合わせて動き、止めると低いまま止まる。アルバムの画面では曲番号の代わり。前は右端に「♪」を出していた（やめた。よく聴く25曲の回数はそのまま）。エミュレーターで確認
> - メモリで待たせない（v70）: 端末のメモリ（nubia S2 は約 5.6 GB、空き約 3 GB）の 1/6（最大 1 GB）まで、絵の置き場に使う（ArtStore）。絵は画面用のメモリ（HARDWARE の Bitmap）に置くので、Java ヒープ（上限 512 MB、largeHeap。端末の設定でこれ以上は上げられない）には数えない。(1) 再生画面のジャケットと背景の色をアルバムごとに覚え、次と前の曲の分（歌詞も）を、曲が変わって 0.8 秒後に先に読む。(2) 全部のアルバムの小さい絵（480 px）を、曲を読み込んで 3 秒後に裏で作り、本体（files/art）にも JPEG で保存する。もうないアルバムの分は消す。(3) 次の曲のファイルを一度読んで、端末のページキャッシュに乗せる（256 MB まで）。(4) 端末が苦しいと言ったら（onTrimMemory・onLowMemory）手放す。エミュレーターで確認: ジャケット付きのアルバム 80 枚で、初回は約 5 秒で全部作り（70 MB）、立ち上げ直したあとは保存から約 0.5 秒。別のアルバムの次の曲へ送って 0.25 秒後の画面で、もう絵と色が出ていた。Java ヒープは 15 MB のまま。実機（本番の曲数）では未確認
> - 5分つけておく（v62）: 実機で、端末の設定（60秒）を過ぎても90秒たって画面がついたままなのを確認。5分で消えること・再生中に消えないことは未確認
> - 記録の曲の切り替わりで、曲が終わって次へ進んだときも再生の本体が「並びが変わった」と知らせてくるので、記録は「changed」と書く（前は「new queue」と書いていた）
> - v62: ロックを掛けたら1回しっかり（ブーッ）、外したら2回（ブルブル）震える（振動の設定が Off でも）。最後に触ってから5分は画面をつけておき、再生中で Pocket Guard が Off ならずっとつけておく（覆われているときはつけない）。ポケット対策は、センサーの知らせが来なくても、端末が起きているのに画面が消えている時間で眠らせる（v61 までの実機で、覆われたまま5分以上眠らなかったため）。起動画面に献辞の一行。lint・detekt を黙らせる印（@Suppress・@SuppressLint）を wheel のコードから全部なくし、書き方で通るようにした。記録を adb の logcat（タグ WheelEvent）にも出す。テスト・lint・detekt は通った。実機では未確認
> - 消えた曲が再生の並びに残っているとき（v59）: 止まっている間に、カードにある最後に聴いた曲の並びに差し替える（鳴らさない）。そのままだと ▶ やイヤホンのボタンで何も鳴らなかった。実機で、曲を消して立ち上げ直すと差し替わり、再生のボタンで鳴ることを確認
> - 管理役が設定を戻したとき（v59）: テーマ・EQ・クリック音・振動・ロックの設定を、動いているプレーヤーにすぐ効かせる（未確認）
> - 出来事の記録（v60、`EventLog.kt`）: 起動・画面の点く／消える・ロック・ポケット・曲の切り替わり・再生／停止・再生のエラー・カードの抜き差し・フォルダ選び・設定の変更・落ちたとき、を時刻つきで1行ずつ `files/logs/events.log` に書く。書くのは専用のスレッド1本で、ファイルは 1 MB ずつに分け（名前は最初の行の時刻）、合計が 1 GB を超えたら古い方から消す（v61。v60 は 1 MB まで）。本体の空きが 2 GB を切ったら書かない。取り出すときもファイルを丸ごと全部は読まず、古い方から 128 KB ずつ。再生の出来事は再生の本体に聞き手として付けているので、画面が消えていても記録される。管理役が `SettingsBackupProvider` の `log`（前回の続き）で取り出して送る（管理役の README）。ビルドとテストは通った。実機で記録が書かれているかは未確認（リリース版は adb で中を読めない。新しい管理役を入れたら確かめる）
> - トップのジャケットの並び（v53）: アルバム名のタグがない曲は、曲の入ったフォルダを1つのジャケットとして出す（それまではタグのない曲が出なかった）。実機で確認
> - トップとホイールの下の帯（v52）: トップは Playlists・Artists・Albums・Folders・Settings だけ（「Library」の題、Now Playing・Songs・Genres の行はなし。Playlists の中に Favorites・Top 25 Most Played・Recently Added、v53）。再生中の曲の帯は、画面の中ではなくホイールの下に浮かせて出す。再生中は再生中の曲、止まっているときは最後に聴いた曲（「Last played」）。再生の並びの今の曲がカードから消えていたら、カードにある最後に聴いた曲を出す（v54、実機で確認）。タップで再生中の画面、▶ で続きから。実機で確認
> - 早送り・早戻し（v52）: ▶▶・◀◀ を 0.5 秒押し続けると、離すまで 0.2 秒ごとに 3 秒ずつ（2 秒たつと 10 秒ずつ）進む・戻る。短く押すのはこれまでどおり次の曲・前の曲。実機で確認
> - ランダムと繰り返し（v52）: Settings の一番上に Shuffle（Off・On）と Repeat（Off・All・One）。Sockhop の仕組み（Media3 の shuffle・repeat）をそのまま使う。再生中の画面の右上に ⇄・↻・↻1 の印。実機で確認。Shuffle の On・Off は設定の値を出す（v53。1曲だけの並びでは Sockhop が並べ替えないので、再生の状態を見ると On でも Off と出ていた）。実機で確認
> - 音に合わせて動くバー（v52、`Spectrum.kt`）: 再生中の画面の曲名の下に16本のバー。音の出口（`app/src/main/cpp/aaudio_sink.c`）で、スピーカーに送った音を少し取っておき（スピーカーの遅れの分を差し引いて、いま聞こえている所）、FFT で 60 Hz〜16 kHz を対数の間隔で16に分けて -60〜0 dB を高さにする。曲は高い音ほど弱いので、1 kHz を境に 1 オクターブ 3 dB 持ち上げる（v55）。上がるときはすぐ、下がるときはゆっくり。再生中の画面を開いている間だけ計算する。実機で、高さの変わる音でバーが左から右へ動くこと、ベース・和音・ドラムを合わせた試験用の曲で拍に合わせて動くことを確認。本物の曲では未確認
> - 静的解析（v52）: Android Lint と detekt（Kotlin、wheel のコードだけ）。`./gradlew :app:lintRelease :app:detekt`。前からある指摘は `app/lint-baseline.xml`・`app/detekt-baseline.xml` に入れ、新しく増えた指摘で止まる。wheel のコードの Lint の指摘は直した（v53。残りは元の Sockhop の分）。detekt の残り（WheelApp などの長くて込み入った関数）は baseline に入れたまま。detekt の設定は `app/detekt.yml`（Compose に合わせて少しゆるめた）。detekt は Apache-2.0 の、ビルドのときだけ使う道具（アプリには入らない）
> - アルバムの画面の上（v51、`AudioInfo.kt`）: アルバム（タグのアルバムか、曲だけが入ったフォルダ）を開くと、Apple Music のアルバムの画面のように、大きなジャケット・アルバム名・アーティスト・「ジャンル · 年」・形式を出し、曲の左に曲番号を出す。形式は「FLAC · 96 kHz / 24-bit」「MP3 · 128 kbps · 44.1 kHz」のように1行で、ロスレスには「Lossless」（48 kHz を超えて 24-bit 以上は「Hi-Res Lossless」）の印。形式・周波数・ビットレートは Rockbox のタグ読み取りから、ビット数は FLAC（STREAMINFO）と WAV（fmt）のファイルの頭から読む（ほかの形式のビット数は出さない）。実機で、手で作った 96 kHz / 24-bit の FLAC と MP3 で確認（試験用の曲は消した）。本物の FLAC・M4A では未確認
> - 下の帯とトップのジャケットの並び（v50）: 一覧の画面の下に、Apple Music のような再生中の帯（ジャケット・曲名・アーティスト・再生／一時停止）を出す。どのフォルダを見ていても出て、タップで再生中の画面へ。曲名とアーティストはタグから（立ち上げ直したあとの再生の並びはファイル名しか持たないため）。鳴らす曲の並びがないときは「Last played」として最後に聴いた曲を出し、タップでそのフォルダの並びで鳴らす（Sockhop が再生の並びを残すので、実機ではまだこの形になっていない。未確認）。トップから Genres を外し、メニューの下に「Recently Played」（最近聴いたアルバム6つ）と「Recently Added」（最近入ったアルバム6つ）をジャケットで並べる。実機で、帯がほかのフォルダでも出る・帯の再生／一時停止・アルバムを聴くと Recently Played に出る、を確認（試験用の曲は消した）
> - トップの画面は Apple Music のライブラリの画面に寄せた（v48、`MenuIcons.kt`）: 題は「Library」。メニューの各行の左に線のアイコン（自前で描いた。アイコンの部品は足していない）。メニューの下に「Recently Added」として、最近入ったアルバム6つのジャケット（埋め込みの絵か cover.jpg など。なければ ♪）を2列で並べ、名前とアーティストを下に出す。ホイールはメニューの行からジャケットへ続けて動き、選んだジャケットは枠で示す。真ん中で開く、長押しでお気に入り。行の高さがそろわない画面でも選んだものが見えるように、追いかけるスクロールを実際の位置で決めるように直した。実機で確認（試験用の曲は消した）
> - ライブラリの並びは Apple Music に合わせた（v46、`Catalog.kt`）: トップは Now Playing（再生中のときだけ）・Playlists・Artists・Albums・Songs・Genres・Folders・Settings。Playlists の中は Favorites（お気に入りのアルバム・フォルダと曲）・Top 25 Most Played・Recently Added（新しく入った50曲）。Artists → アーティスト → 「All Songs」とアルバム → 曲。Albums と Genres → アルバム → 曲。Songs は全部の曲を曲名の順。曲の行はタグの曲名（なければファイル名）、アルバムの行と Songs の行は名前の下に小さくアーティストを出す（「Unknown Artist」は出さない）。実機で、タグ付きの MP3（ジャンルつき）で全部の階層をたどり、再生まで確認。試験用の曲は消した
> - トップはメニューだけ（v44、v46 で上の並びに変えた）: Now Playing（再生中のときだけ）・Favorites・Most Played・Artists・Albums・Folders・Settings。アルバム名やフォルダ名を並べるとごちゃごちゃするので、カードのフォルダは「Folders」の中に入れた（中身はこれまでの入口と同じ）。実機で確認
> - 曲目はメモリに持つ（`WheelLibrary.index`）。起動したとき・microSD の抜き差し・フォルダの選び直しのときに木を丸ごと読み、フォルダを開くときはカードを読まない。読んだ木は `files/library-index` にも置き、起動したらまずそれで一覧を出して、裏で読み直して違えば差し替える。画面を点けただけでは読み直さない（抜き差しは画面が消えている間も受け取る。念のためストレージの状態が変わったときも読み直す）。実機（nubia S2、内部ストレージ）で測った読み直しの時間: 13曲 0.13〜0.2秒、空ファイル 3000曲・109フォルダ 3.4〜4.7秒。3000曲でも保存した一覧で起動直後から操作でき、曲を減らすと起動時の読み直しで差し替わることを確認。本物の microSD での抜き差しは未確認（手元の端末にカードが入っていない）
> - 変わったかどうかは MD5 で見る: 全部のファイルとフォルダの「場所・大きさ・更新日時」を場所の順に並べた MD5（中身は読まない。3000曲だと数 GB になるため）。実機で、ファイルを足す・同じ名前で大きさを変える・消す、のどれでも MD5 が変わり、変えないときは同じになることを確認。フォルダの更新日時も入れているので、足して消すと元の曲目でも1回読み直しになる（害はない）。保存した一覧ファイル（`files/library-index`）にも本文の MD5 を付け、合わないときは使わずに読み直す。合っているときに使えることは実機で確認、壊れたときの動きは未確認（本番版ではアプリのファイルを書き換えられない）
> - エミュレータで確認したこと: ホイールで一覧をたどって再生、音量、テーマの切り替えと取り消し、EQ が Rockbox の設定に入ること、仮想 SD の抜き差し、MENU 長押し

## バグとテスト

前に見つかったバグは、また起きたらテストで落ちるようにしてある（`./gradlew :app:testDebugUnitTest`）。新しいバグを直したら、ここに1行足す。テストはどれも JVM で動き、端末はいらない。

| いつ | どう壊れていたか | テスト |
|---|---|---|
| 2026-12-18（95） | プレイリストの中の消えた曲が一覧で見分けられず、選ぶと黙って次へ飛ばされた | `RegressionTest.missingSongsAreLeftOutOfTheQueue` |
| 2026-12-18（94） | Folders が段を飛ばし、アーティストが1組だと `Music` もアーティストも出ず、2組目で入口の形が変わった | `RegressionTest.foldersKeepTheRealLevels`・`foldersHideOnlyThePlaylistFolder` |
| 2026-12-18（92） | 再生画面でジャケットをタップしても何も起きず、歌詞が出ないと思われた | `RegressionTest.tapShowsLyricsWhenThereAreSome` |
| 2026-12-17 | Auto Lock を Off にしても画面が消えるとロックが掛かる、を防ぐ | `RegressionTest.autoLockOffDoesNotLockWhenTheScreenGoesOff` |
| 2026-12-17（87） | 画面の音量のバーのタップが端末の1目盛り（150段の1）しか動かず、効かないように見えた | `VolumeTouchTest.wheelStepMatchesTheDevice` |
| 2026-12-17 | Rename a Song で曲番号が二重になった | `RenameTest.titleThatAlreadyHasTheNumber` |
| 2026-12-17 | 大文字小文字だけ違う名前に変えると「 (1)」が付き、歌詞の名前とずれて出なかった | `FileNamesTest.caseOnlyRenameGoesThroughAnotherName` |
| 2026-12-17 | Get Song Info で歌詞を入れても、前に鳴らした曲では起動し直すまで出なかった | `MemoTest.remembersNothingFoundUntilTheLibraryChanges`・`aResultFoundWithAnOldLibraryIsNotKept` |
| 2026-12-16 | 曲にもフォルダにも絵がないアルバムで、一覧には絵が出るのにほかの画面は ♪ | `RegressionTest.songWithoutArtUsesTheAlbumTile` |
| 2026-12-16 | アルバムの一部しかないフォルダで、1曲だけ合うシングルが上に来た | `AlbumMatcherTest.partOfAnAlbumBeatsSingleAndBestOf` |
| 2026-12-16 | 前面カメラに手が近づいただけで画面が消えた | `GuardTest.sleepsSoonButNotOnABriefWave` |
| 2026-12-15 | AcoustID の本物の答えでは盤がアルバムの中にあり、1枚も見つからなかった | `MbJsonRealTest.releasesInsideReleaseGroupsAreRead` |
| 2026-12-15 | 録音の id が違うと、同じ曲名でも合わないとされた | `AlbumMatcherTest.sameTitleOnAnotherRecordingStillMatches` |
| v69 | 画面を離れて戻ると、つけておく印が付かず1分で画面が消えた | `RegressionTest.keepOnFlagIsPutBackAfterLeaving`・`keepOnFlagIsOffBeforeSleeping` |
| v66 | 更新や落ちたあとの立ち上がりでもロゴが出た | `IntroTest.showsOncePerBoot` |
| v59 | 消えた曲が再生の並びに残り、▶ やイヤホンのボタンで何も鳴らなかった | `RegressionTest.goneSongInTheQueueIsReplacedOnlyWhenPaused` |
| v26・v27 | 曲の足し引き・差し替え・名前の変更を見落とさない。カードが抜かれているときに一覧を空で上書きしない | `RegressionTest.librarySignatureNoticesEveryChange`・`emptyCardKeepsTheSavedLibrary` |

`RegressionTest` のうち最初の 8 件は、直す前の書き方にわざと戻すと落ちることを確かめた（2026-12-18、7 か所を戻して 7 件が落ちた。`keepOnFlagIsOffBeforeSleeping` は戻した所と関係しない）。画面の見た目・端末のセンサー・ZTE の機能（「画面上部を覆わないでください」）のように、JVM で試せないものは表に入れていない。

## 本家 Sockhop について

An Android music player with Rockbox's "more is more" approach: every
setting exposed, nothing hidden for your own good.

**Sockhop is a derivative work (a fork) of [Rockbox](https://www.rockbox.org/),
the open source firmware for digital audio players. It is not made, endorsed
or supported by the Rockbox project; please report Sockhop problems here, not
to them.** It is maintained by [greenjon](https://github.com/greenjon).

Sockhop is a Kotlin app built on Rockbox's own codec and DSP library
(`lib/rbcodec`), compiled with the Android NDK. The Rockbox source is a git
submodule in `third_party/rockbox` and is used unmodified, with all its
copyright files and notices. Sockhop source files that port or derive from
Rockbox code name the Rockbox files and their copyright holders in their
headers; Rockbox's full contributor list is `third_party/rockbox/docs/CREDITS`
and is shown in the app (System › Credits). The interface follows
Rockbox's cabbiev2 theme by Johannes Voggenthaler, Apoo Maha, Marc Guay, Alex
Vanderpol, Jerry Lange, Keith Perri, Mark Fawcus and Marianne Arnold (based on
Cabbie by Yohann Misquitta).

Much of it is written with AI help, hence the "slop" in its app ID.

<p>
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="19%" alt="Now Playing, Cabbie layout">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="19%" alt="Now Playing, Big Art layout">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="19%" alt="An album in the database, with the mini-player">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="19%" alt="Sound Settings">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="19%" alt="Graphical EQ">
</p>

## Status

Get it on [F-Droid](https://f-droid.org/packages/llm.slop.sockhop/) or download
the APK from [Releases](https://github.com/greenjon/sockhop/releases) (Android 9
or later, arm64 or x86_64). Both are the same APK signed with the same key, so
either one updates the other.

What's in it: Rockbox's codecs and DSP, gapless playback and crossfade;
Rockbox's whole Settings menu, saved as `config.cfg`; a file browser, the
database (Rockbox's `tagnavi.config` menus, with runtime data and ratings),
playlists, bookmarks, cuesheets, A-B repeat, the sleep timer, the Quick
Screen, Shortcuts, a customisable main menu and the System menu; and the
music plugins Random Folder Advance, LRC Player, Last.fm Logger and Alarm
Clock. The interface is built for touch: a
mini-player on every list, gestures on the playing screen, a draggable scroll
bar, five playing-screen layouts (one of them, Rater, for rating tracks a tap at a time), and Rockbox's theme colours with a colour
picker and bundled themes. Playback runs in a Media3 session service, so it keeps playing with
the screen off, shows a media notification, answers
headset/Bluetooth/lock-screen buttons, handles audio focus and pauses when
headphones are unplugged.

Tested on a Unihertz Jelly Star (Android 13, arm64) with a library of about
5,600 tracks on an SD card. Its menus come in Rockbox's 48 languages, and it works with
TalkBack. Plans (more music plugins, faster scans) are in
[docs/ROADMAP.md](docs/ROADMAP.md).

The [Sockhop Manual](docs/manual/README.md) explains how to use it.
Known differences from Rockbox are listed in [docs/DIFFERENCES.md](docs/DIFFERENCES.md).


## 2.0.0（作業中、`v2` ブランチ）: 曲名とジャケットの自動取得

依頼書は `V2_PROMPT.md`。1.x（`wheelplayer` ブランチ）は安定版として残す。決めたこと: 画面の文言は英語、MusicBrainz の User-Agent の連絡先はこのリポジトリの URL。

| 部分 | 状態 |
|---|---|
| Chromaprint 1.5.1・TagLib 2.0.2（`third_party/` の submodule） | `android-native/build_wheeltag.sh` で `libwheeltag.so`（arm64-v8a・x86_64）にビルドできる。FFT は同梱の KissFFT。libsockhop.so（STL なし）とは別のライブラリにし、C++ ランタイムは静的に入れた。両方とも `docs` という名前の手順を持っていてぶつかるので、別々にビルドしてからつなぐ |
| 指紋 | 同じ PCM（44.1kHz・ステレオ・60秒の試験音）の指紋が、Mac とエミュレータ（arm64）で1文字残らず一致（`android-native/wheeltag/selftest.cpp`）。AcoustID のサーバーに通るかは、API キーが来てから確かめる |
| タグ | TagLib で WAV と MP3 に日本語のタイトル・アーティスト・曲番号を書いて読み直せた（エミュレータと Mac。MP3 は ID3v2.4・UTF-8 で、両方の出力がバイト単位で同じ）。FLAC・M4A・OGG とジャケットは未確認 |
| アルバムの決め方（`wheel/tagger/AlbumMatcher.kt`） | 盤ごとに「このフォルダの何曲を含むか（一致度の重み）」と「曲数の差（1曲につき 0.3 曲分の減点）」で点を付け、同じアルバムの再発盤（同じ release group・同じ曲数・同じファイル）を1つにまとめる。まとめた中では国 JP・文字 Jpan・言語 jpn の順で日本盤を選ぶ。別のアルバムの差が半曲分より小さいときだけ選んでもらう。割り当てで、合わない曲・同じ曲に2つ当たったもの・一致度 0.8 未満・長さが7秒より違うものはチェックを外す。JVM のテスト10本（`AlbumMatcherTest`、素直な1枚・ベスト盤に散らばる・日本盤と海外盤・曲数の違う盤・1曲も合わない・同じ曲番号に2つ・別のアルバムが近い）が通る |
| 画面と流れ（`wheel/tag/`、2026-12-15） | Settings → Get Song Info: アルバムのフォルダを選ぶ → Wi-Fi の確認 → 指紋を取って AcoustID に聞く（MENU で中止）→ 候補が近ければアルバムを選ぶ → 変更の一覧（行ごとに ON/OFF、ジャケットがあれば ▣）→ Write Changes。Settings → Undo Last Get で直前の1回分を元に戻す。音は MediaExtractor・MediaCodec で先頭 120 秒を 16 bit PCM にして Chromaprint へ。書き込みは、アプリの中の写しに TagLib でタグとジャケット（500 px の JPEG）を書いて読み直し、手をつける全ファイルと cover.jpg を退避・記録してから置き換え、名前を「NN 曲名.拡張子」にする。途中で止まったら次の起動で退避から戻す。退避は「元に戻す」の材料になる |
| 本物の答えで分かったこと（2026-12-15） | AcoustID の答えでは、盤は録音の直下ではなくアルバム（releasegroups）の中に入っている（作った fixtures の形と違い、最初は1枚も見つからなかった）。また、1つの指紋の塊に付いた録音は全部同じ一致度で返り、別の曲の誤登録も混ざる。meta に sources を付け、登録回数が少ない録音ほど一致度を下げる（最大で半分）。録音の id が盤と違っても、同じ曲名ならその曲に当てる（Is This It の Last Nite で起きた）。どれも本物の答えを小さくしたものでテストにした |
| エミュレータで確かめたこと（2026-12-15） | The Strokes「Is This It」（MP3 11 曲、タグを全部消して Track01〜11 に改名した写し）: 44 秒で調べ終わり、候補の1位が正しい盤（2001・JP・11 曲）。11 曲とも正しい曲名・曲番号、ジャケット 500×500、タグ（ID3v2.4）を確認。一覧と再生画面に曲名とジャケットが出た。Undo Last Get で、名前も中身も元のファイルと md5 が一致。書き込みの途中（4 曲目のあと）で強制終了 → 次の起動で自動的に戻り、md5 が一致。Wi-Fi なし・見つからないアルバムで案内が出て落ちない。「Room on Fire」（M4A 11 曲、タグあり）: 書き込み・再生・ジャケット表示・元に戻す（md5 一致）を確認 |
| アルバムの決め方の修正（`wheel/tagger/AlbumMatcher.kt`、2026-12-16） | フォルダにアルバムの一部しかないとき、その曲が入ったシングルが上に来ていた（実機で「Room on Fire」の 3 曲が、1 曲しか合わないシングル「Reptilia」より下）。曲数の差の減点を、2 曲分までは 1 曲 3 点、その先は 1 曲 1 点にした。JVM テスト: 3 曲だけのフォルダでアルバム → シングル → 46 曲のベスト盤の順、11 曲のうち 1 曲がベスト盤にしか結びつかなくてもアルバム。エミュレータ: Room on Fire の 3 曲のフォルダで、選ぶ画面を出さずに Room on Fire（最初に試した「減点に上限をつける」直し方では 46 曲のベスト盤と同点で 1 位になったので、この形にした）、11 曲のフォルダでも Room on Fire。書き込みはせず、ファイルが変わっていないこと（md5）を確認。実機では未確認 |
| 裏で続ける（`SongInfoFlow.kt`・`WheelActivity.kt`、2026-12-16） | 調べている途中（指紋・アルバム・歌詞）に MENU を押すと、画面は閉じて裏で続ける（前は MENU で中止）。下の帯の2行目に「Listening to the songs… 5 / 11 songs」のように進み具合を出し、帯をタップするとその画面を開く。終わったら（候補選び・変更の一覧・お知らせ）ブルブル（2回）と「Song info is ready. Tap the bar below.」を出す。Get Song Info をもう一度開いても、裏のものがあればその続きを開く。止めるのは、その画面で真ん中。書き込み・名前の変更・元に戻すは今までどおり（数秒、離れられない）。エミュレータ（ロックダウン中に入れ替えて確認）: 曲を鳴らしたまま 11 曲のフォルダで始めて MENU → Artists → The Strokes を見ている間に 5 / 11 と進み、約 40 秒で「ready」とブルブル（振動の記録で確認）、帯のタップで変更の一覧、その間ずっと再生が続いた。真ん中で止まる（記録に stopped）。書き込みはせず。実機では未確認 |
| 実機で確かめたこと（2026-12-15） | 2.0.0（70）を本番 R2 に置き、nubia（ロックダウン中、家の Wi-Fi）で管理メニューの Check for Updates から更新（「Player 2.0.0 is working」）。カードに置いた試験用の写し（タグなし MP3 11 曲）で: 39 秒で調べ終わり、1 位が正しい盤。11 曲とも正しく書き込み、ジャケットがアルバム画面に出た。Undo Last Get で元のファイルと md5 が一致。カードの元のアルバムには触れていない（Room on Fire の md5 一致）。写しは消した |
| 曲名を手で変える（2026-12-15） | Settings → Rename a Song: アルバムのフォルダ → 曲 → キーボード（Gboard）で新しい曲名 → キーボードの ✓ か Save。曲名のタグ（TITLE）とファイル名の両方を変える。ファイル名の頭の番号（「07 」「1-07 」）と拡張子は残し、ほかのタグと絵はそのまま。タグを読めない形式ならファイル名だけ。置き換えは Get Song Info と同じ退避・記録の仕組みで、Settings → Undo Last Change（旧 Undo Last Get）で、取得でも名前の変更でも直前の1回を戻せる。長押しはお気に入りに使っているので、入口は Settings にした。エミュレータ（ロックダウン中）で確認: キーボードが出る、M4A の曲名とファイル名が変わりほかのタグは同じ、一覧に新しい名前が出る、元に戻すと md5 一致、MENU でやめると何も変わらない。実機では未確認（2.0.0 の 70 には入っていない） |
| 長押しのメニュー（2026-12-15） | 一覧の行の長押し（指でもホイールの真ん中でも）と、再生中の画面での真ん中の長押しで、Apple Music のようなメニューを出す（前はすぐにお気に入りを付け外ししていた。再生中の画面の ♡ はそのまま）。曲: Add/Remove Favorites・Rename・Get Song Info & Artwork（その曲のフォルダ）。アルバム・フォルダ: Add/Remove Favorites・Get Song Info & Artwork・Rename Songs。Albums の行は、曲が1つのフォルダにまとまっているときだけ取得と名前の変更を出す。メニューから始めたときは、MENU で一覧に戻る。エミュレータ（ロックダウン中）で確認: 曲・アルバム・フォルダの長押し、真ん中の長押し、お気に入りの付け外し、Rename がすぐ入力から始まる、フォルダから取得が始まる。実機では未確認 |
| 未確認・未着手 | 日本の CD。MusicBrainz の 503 を実際に受けたときの画面（再試行は JVM テストのみ）。FLAC・OGG。LRCLIB に日本の曲がどれだけあるか。2.0.0 の版番号と fastlane の changelog |
| アルバムが並ぶ画面（`AlbumGridScreen`、2026-12-15） | Apple Music のアーティストの画面のように、曲がなくアルバムが2つ以上ある画面（Artists のアーティスト、Albums、ジャンル、アルバムのフォルダが2つ以上入ったフォルダ）では、上に丸いジャケット（最初のアルバム）と名前、「▶ Play」「⇄ Shuffle」のボタン、その下にジャケットを2列で並べる。アーティストの画面ではジャケットの下にアルバムの年、ほかではアーティスト。アルバムでないフォルダ（アーティストの「All Songs」、アーティストごとのフォルダなど）は、ジャケットの下（一番下）に1行ずつ。見出しとジャケットの1段はどちらも画面のちょうど半分の高さ、一番下のフォルダはまとめて半分か画面1つ分の箱にするので、画面にはいつも段がぴったり収まり、ジャケットが画面の端で切れない（2026-12-15、切れて見えると言われて直した）。アルバムが1つだけの画面は今までどおりの一覧。ホイールはボタン → ジャケット → 一番下のフォルダと続けて動き、画面はついてくる。Play は並んだアルバムを順に（それぞれ曲順で）、シャッフルを切って1曲目から。Shuffle はシャッフルを入れて、どこかの曲から。ジャケットの長押しはアルバムのメニュー。どれがアルバムかは、曲のデータベース（タグのアルバムか、曲が直接入ったフォルダか）で決める。曲が直接入ったフォルダは今までどおりの一覧。エミュレーター（ロックダウン中）で確認: The Strokes の画面、入れ子にした2アルバムのフォルダ、80アルバムの ArtTest で、ジャケットが並び、回すと枠が移って画面がついてくる。Play で「1 of 11」の1曲目から、Shuffle でシャッフルが入って別の曲から鳴る。真ん中でアルバムが開き、MENU で同じ場所に戻る。長押しでアルバムのメニュー。アルバム1つのアーティストは一覧のまま、カードの一番上（アルバムでないフォルダ3つ・アルバム3つ）はジャケットの下に3行。80アルバムで下へ回しても上へ戻しても、段が画面の端で切れない。実機では未確認 |
| 歌詞の取得（`wheel/tagger/Lrclib.kt`・`LyricsFiles.kt`、2026-12-15 につないだ） | Get Song Info でアルバムが決まったら、見つかった曲ごとに LRCLIB（lrclib.net、無料・API キーなし）から歌詞を取り、Write Changes のときに曲の横へ保存する（時刻つきは `.lrc`、時刻なしは `.txt`、UTF-8。インスト曲は取らない）。まず `/api/get` に曲名・アーティスト・アルバム・長さを渡し、なければ `/api/search` で探し直して、曲名とアーティストが合い長さが3秒以内のものから、時刻つき > アルバム名が合う > 長さが近い の順で選ぶ。もう歌詞のファイル（同じ名前の .lrc・.lrc8・.snc・.txt）がある曲は取らず、自分で置いた歌詞は上書きしない。曲の名前が変わるときは、その歌詞のファイルも同じ名前に変える（取得でも Rename でも）。歌詞が取れなくても（通信の失敗も）、曲の情報とジャケットはそのまま書ける。変更の一覧で歌詞がある曲に「♪」、終わりに「Added lyrics for N.」。新しく作った歌詞のファイルは SafeRewrite の記録に名前を先に書いてから作るので、途中で止まっても消せる。「Undo Last Change」で保存した歌詞も消し、名前を変えた歌詞は元の名前に戻す。エミュレーター（ロックダウン中）で、タグのない The Strokes『Is This It』11曲で確認: 10曲の歌詞が取れて .lrc で保存され、自分で置いた Track03.lrc は取りに行かずに「03 Soma.lrc」へ名前だけ変わった。再生画面で歌詞が時刻どおりに出た。元に戻すと .lrc が全部消え、Track03.lrc が元の名前と中身に戻り、曲の大きさも元どおり。Rename でも、Track01.lrc が「Track01Hello.lrc」へ曲と一緒に変わり、元に戻すと Track01.lrc に戻った。実機（nubia、76）でも、カードに写した『Room on Fire』3曲で、3曲とも .lrc が保存され、再生画面に歌詞が出て、元に戻すと .lrc が消え曲は元と同じ中身（md5 一致）に戻った。歌詞は著作権があるので、端末に保存して聴くだけにし、配らない |
| 追加で決めたこと（2026-12-12） | ジャケットを自分で付けられるようにする。microSD に入っている画像（jpg・png）をアプリの中でホイールで選び、正方形に切り取って 500px にし、自動取得と同じくタグと `cover.jpg` に書く。「直前の取得を元に戻す」で戻せる。カメラで撮る方法と、Cover Art Archive への登録は入れない。画面はなるべく簡単に: フォルダの画像（`cover.jpg` も含めて同じ扱い）を名前で1行ずつ並べ、選んでいる画像を上に大きく出す。真ん中で決める、MENU でやめる。1枚だけでも勝手には決めない。選ばなかった画像には触らない |

## Settings, straight from Rockbox

Sockhop's Settings menu is Rockbox's. `settings-gen/` compiles Rockbox's own
`apps/settings_list.c`, the Settings menus in `apps/menus/` and the value
formatter (`option_get_valuestring()`) for Rockbox's hosted app target, walks
the real tables and writes `app/src/main/assets/rockbox_settings.json`: every
menu, setting, default, range, option and the exact text Rockbox shows for
each value. Regenerate it after updating the submodule:

```sh
settings-gen/gen_settings.sh
```

Settings are stored as a Rockbox-format `config.cfg`, and Manage Settings can
save and load `.cfg` files that Rockbox itself reads. Sound settings reach the
DSP the way Rockbox's `settings_apply()` does; bass, treble, balance, channels
and stereo width go through Rockbox's unmodified `firmware/sound.c`. Settings
Sockhop doesn't act on yet are shown dimmed and still saved. Playback
Settings follow Rockbox's rules too: shuffle and Play Selected First reorder
the playlist like `playlist_randomise()`, Repeat (All/One/Shuffle) steers
gapless playback, Next/Previous go through `play_hop()` (Skip Length, Skip to
Outro, Prevent Track Skipping, Rewind Across Tracks), and pausing honours
Rewind on Pause and Fade on Stop/Pause. Crossfade works like Rockbox's
`pcmbuf.c`: decoded audio queues in a PCM buffer (`engine/sb_pcmbuf.c`) that,
with crossfade on, runs the fade-out delay + duration + 1 s ahead; at a track
change the buffered tail is faded out and the new track mixed in, with all six
modes, both delays and durations, and Mix mode. Also in step with Rockbox:
Single Mode, Party Mode, A-B repeat (with A and B buttons on the playing
screen), Track Skip Beep, Auto-Change Directory, Logging, Album
Art, FF/RW acceleration, playlist resume with Rewind Before Resume and Start
Screen, Automatic Resume, cuesheets (embedded, chapters and .cue files),
bookmarks, the sleep timer and Idle Poweroff. Playlists work like Rockbox's
`playlist.c` and `playlist_catalog.c`: the Playing Next menu (Play Next, Add,
Play Last, the shuffled and queue variants, per the Current Playlist
settings), queued tracks that drop out once played, `.m3u`/`.m3u8` files
(relative paths and Windows-style paths included), the Playlist Catalog in
`Playlists/`, Save Current Playlist, Add to Playlist, Create Playlist, Search
in Playlist, and the playlist viewer. The context menus are `onplay.c`'s: the
playing screen's menu with its configurable items (While Playing Screen
settings), and the file browser's Rename, Cut, Copy, Paste, Delete, Create
Directory, Properties, Show Track Info and Set As. The pitch screen is a port
of Rockbox's pitch screen plugin, with rate, semitone and timestretch modes,
and its arithmetic is checked against Rockbox's C in the unit tests. With
Gather Runtime Data on, the database keeps Rockbox's play counts, ratings,
play time, last played and autoscore, which fill the Playback History and
User Rating menus of Rockbox's `tagnavi.config`; Export and Import
Modifications use Rockbox's `database_changelog.txt` format. The Shortcuts
menu reads and writes Rockbox's `shortcuts.txt` format (browse, file,
playlist menu, setting, apply, time, separator), fed by "Add to Shortcuts" in
the file browser and a setting's long-press menu, which also sets the four
Quick Screen items. Plugins are ported one at a time in Kotlin: so far
`random_folder_advance_config` (with Rockbox's `folder_advance_list.dat`)
`lrcplayer` (.lrc/.lrc8/.snc/.txt and ID3 SYLT/USLT lyrics, word wipe) and
`lastfm_scrobbler` (playback log to an Audioscrobbler `.scrobbler.log`) and
`alarmclock`. Rating tracks is the Rater playing-screen layout (`slop-rater`:
one tap per star, then the next unrated track; the ratings go to
`database_changelog.txt` on the card).

## Layout

| Path | What |
|---|---|
| `third_party/rockbox` | Rockbox, unmodified (git submodule) |
| `engine/` | Playback engine (derived from Rockbox's `warble` test player), PCM buffer with crossfade, settings bridge |
| `settings-gen/` | Extracts Rockbox's settings and menus into JSON |
| `host/` | Linux test driver (`sb_cli`): decode to WAV with any DSP setting |
| `android-native/build_rockbox.sh` | Builds Rockbox's codecs/libraries with the NDK through Rockbox's own `configure` |
| `app/` | The Android app (Kotlin + Compose, JNI, AAudio output) |

## Building

```sh
git submodule update --init --depth 1
make -C host rockbox && make -C host     # optional: host test driver
android-native/build_rockbox.sh          # Rockbox for arm64-v8a + x86_64
./gradlew assembleDebug                  # needs JDK 17 and NDK 29.0.14206865
```

Releases are built and signed locally with `scripts/release.sh 1.0.0`,
which needs the release key in `key.properties` (not in the repository).
GitHub Actions builds the codecs, runs the tests and builds a debug APK on
every push.

Codecs ship in the APK as `lib/<abi>/libsb_<codec>.so` and are loaded with
`dlopen`, the same way Rockbox's hosted builds load `.codec` files.

### Known gaps

- `sid` (cRSID) uses GCC nested functions, which the NDK's clang rejects.
- `ape` on x86_64 only: its MMX inline assembly doesn't build with clang
  (phones are arm64, which is fine).

## License

GPL-2.0-or-later, the same as Rockbox. Sockhop is not and will never be
sold.

**To the Rockbox project:** if you ever want to adopt, fork, rename or merge
any of this as Rockbox, you are more than welcome and have my full support.
The app's name lives in one place, so a fork can rename it quickly.

Contributions are accepted under GPL-2.0-or-later with a `Signed-off-by` line
([Developer Certificate of Origin](https://developercertificate.org/)). There
is no contributor license agreement (CLA).
