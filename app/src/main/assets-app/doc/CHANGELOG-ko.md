******

### 배포 기록

******

# v6.8.1

###### 2026/11/06

* `추가` "플러그인 필요" 대화상자, 플러그인이 없어 스크립트가 실패했을 때 (OpenCV 플러그인을 설치하지 않은 상태에서 images 모듈의 색상 찾기 메서드를 호출한 경우 등) 없는 플러그인을 나열하며, "설치"를 누르면 해당 플러그인이 미리 선택된 상태로 플러그인 설치 마법사가 열림; 포그라운드 화면이 없으면 (백그라운드에서 스크립트를 실행하는 경우 등) 대신 알림을 보내고 로그에 "설치" 링크가 포함된 메시지를 출력
* `추가` 공식 플러그인이 내보내는 Java 클래스를 6.8.0 이전과 같은 방식으로 스크립트에서 다시 직접 사용 가능 (현재는 Pinyin4j 플러그인 1.4.0 이상의 Pinyin4j, 예: net.sourceforge.pinyin4j.PinyinHelper; Java Libraries 플러그인 1.0.0 이상의 Apache Commons Lang3, Commons IO, Jackson, 예: org.apache.commons.lang3.StringUtils, org.apache.commons.io.IOUtils, com.fasterxml.jackson.databind.ObjectMapper)
* `추가` 패키징 앱에 스크립트가 사용하는 공식 플러그인의 Java 패키지 (현재는 Pinyin4j 와 Java Libraries 플러그인이 내보내는 패키지)를 포함할 수 있어, 패키징 앱을 실행하는 기기에 이러한 플러그인을 더 이상 설치할 필요가 없음 (패키징 시 클래스 이름으로 스크립트를 검사하며, 클래스 이름을 문자열로 연결하는 등 검사로 찾을 수 없는 방식에는 Java Libraries 라이브러리를 선택할 수 있음; 패키징하는 기기에 해당 플러그인이 설치 및 활성화되어 있어야 하며, 포함하지 못한 경우 "빌드가 성공했습니다" 대화상자에 원인과 해결 방법을 표시)
* `추가` alarms 모듈, 알람 생성, 수정, 삭제 및 조회 (사용자가 플러그인 화면에서 만든 알람 포함), 울리고 있는 알람 제어, 타이머, 스톱워치 및 공휴일 조회 (3-Chime Alarm 플러그인 필요, 각 기능의 사용 가능 여부는 플러그인 버전에 따라 다름)
* `추가` alarms 모듈이 스크립트 연동 지원: alarms.bind 로 알람에 스크립트를 연결하면 울림, 다시 알림, 해제 등의 이벤트가 발생할 때 자동으로 실행 (이벤트 내용은 engines.myEngine().execArgv.alarm 참조, 기기를 처음 잠금 해제하기 전에는 실행하지 않음), alarms.on 으로 실행 중인 스크립트에서 알람 및 타이머 이벤트 수신 (3-Chime Alarm 플러그인 필요)
* `추가` alarms.system, 시스템 시계 앱을 통한 알람 및 타이머 설정, 알람 또는 타이머 목록 열기, 울리고 있는 알람 해제 또는 다시 알림, 시스템의 다음 알람 조회 (플러그인 필요 없음, 실제 동작은 시스템 시계 앱에 따라 다름)
* `추가` camera 모듈, 카메라 목록 조회, ui 레이아웃 또는 부동 창에서 미리보기, 프레임 단위 분석 (프레임은 이미지 객체이며 ocr, barcode 등의 모듈에 바로 전달하여 인식 가능; 콜백 실행 중에만 유효하며 보관하려면 clone으로 복사), 사진 촬영 (플러그인의 뷰파인더 화면을 열어 사용자가 촬영할 수도 있음), 플래시, 줌, 노출 및 초점 제어 (지정하지 않은 카메라, 분석 크기 및 프레임 레이트는 플러그인 설정 화면의 기본값 사용) (ui 스크립트에서 camera.open 은 즉시 반환되고 백그라운드에서 연결되며, camera.list / capabilities / isAvailable / requestPermission 은 UI 스레드에서 Promise 를 반환하고 콜백도 받음) (3-Prism Camera 플러그인 필요) (참조: 예제 코드 > 3-Prism Camera)
* `추가` video 및 audio 모듈 ($video / $audio로도 사용 가능), 동영상과 오디오의 자르기, 이어 붙이기, 속도 변경, 트랜스코딩, 화면 변환, 오디오 트랙 추출 또는 제거, 프레임 추출, GIF 생성, 타임라인 합성, 자막, 믹싱 및 볼륨 조정 등의 가공; 진행률 콜백과 취소를 지원하며 각 메서드에 Promise를 반환하는 Async 버전이 있음 (3-Slate Studio 플러그인 필요, 각 가공의 사용 가능 여부는 플러그인 버전에 따라 다름) (참조: 예제 코드 > 3-Slate Studio)
* `추가` video.record 및 audio.record, 화면 녹화 (마이크 또는 기기에서 재생 중인 소리를 함께 녹음 가능) 및 녹음 (플러그인 필요 없음; 화면 또는 기기에서 재생 중인 소리를 녹음하기 전에 images.requestScreenCapture를 호출해야 함; 녹화를 멈춘 뒤에야 파일을 대상 경로에 저장하며, 취소하거나 실패하면 파일이 남지 않음)
* `추가` Node.js 및 Bun 스크립트에서 video 및 audio 모듈을 지원하며 사용법은 AutoJs6 스크립트와 같음 (Bun 스크립트는 Bun Runtime 플러그인 설정에서 "Bun 동영상 및 오디오"를 켜야 하며, 녹화에는 해당 화면 캡처 및 화면 녹화 권한도 필요)
* `추가` 공식 플러그인이 생성한 코드를 AutoJs6 편집기에서 저장되지 않은 새 스크립트로 열 수 있으며, 사용자가 확인한 뒤 저장 (코드는 직접 전달하면 512 KB 및 200000자 이하, 플러그인이 공유하는 파일로 전달하면 4 MB 이하; 같은 이름의 스크립트가 있으면 파일 이름에 일련번호를 붙임)
* `추가` "AutoJs6 설정 관리" 페이지의 내보내기/가져오기가 공식 플러그인 설정을 지원: 마법사가 앱 설정 분류 다음에 설치 및 활성화된 공식 플러그인을 나열하며, 키 또는 토큰을 포함한 플러그인은 기본적으로 선택 해제되고 선택하면 자격 증명과 같이 암호화하여 저장; 가져올 파일에 이 기기에 설치되지 않았거나 활성화되지 않은 플러그인이 있으면 마법사에서 플러그인 센터를 통해 설치 또는 활성화한 후 가져오기를 계속할 수 있음; "마지막 가져오기 취소"도 플러그인 설정을 복원하며, 주기적 백업에도 플러그인 설정이 포함됨 (키 또는 토큰을 포함한 플러그인 제외); 플러그인이 실행 중이 아니고 시스템이 직접 시작을 허용하지 않는 경우 (ColorOS 등) 플러그인을 먼저 깨운 뒤 설정을 읽고 쓰며, AutoJs6 가 백그라운드에 있고 부동 창 권한이 없으면 깨울 수 없어 주기적 백업에 해당 플러그인이 포함되지 않음 (플러그인 지원 필요, 첫 지원 버전은 3-Macaw Speech 1.5.0, MCP Server 1.3.0 및 3-Stove Agent 1.4.0 이상)
* `추가` 개발자 옵션 페이지에 "플러그인 센터 캐시 정리" 옵션 추가, 온라인 인덱스, 설치된 플러그인 정보, 다운로드한 설치 패키지 및 아이콘 캐시를 정리하고 필요할 때 다시 가져옴 (정리 전에 각 항목의 사용량 표시; 5 분 이내에 다운로드하거나 수정한 설치 패키지는 유지; 아이콘 및 이미지 캐시는 스크립트 UI 의 이미지에도 사용됨) (위치: 설정 > 개발자 > 개발자 옵션 > 캐시와 초기화)
* `추가` 설정 페이지에 "화면 캡처 범위" 옵션 추가, Android 14 이상의 화면 캡처 권한 대화상자에서 단일 앱 또는 전체 화면을 선택할 수 있음 (기본값은 전체 화면; 단일 앱 캡처 시 다른 앱의 플로팅 창이 캡처에 포함되지 않지만 캡처 좌표가 화면 좌표와 다를 수 있고, 선택한 앱이 보이지 않는 동안 화면 갱신이 중지될 수 있음; 다음 화면 캡처 권한 요청부터 적용) (위치: 설정 > 스크립트 실행) _[`issue #591`](http://issues.autojs6.com/591)_
* `추가` speech.prepare/prepareAsync/release 메서드, 첫 받아쓰기나 호출어 전에 음성 엔진을 불러와 스크립트가 끝날 때까지 유지하여 이후 모델 로딩 대기를 없애는 데 사용; speech.listen/wake 메서드가 keepLoaded 옵션을 지원, 세션이 끝난 뒤에도 엔진을 유지; speech.wake 메서드가 background 옵션을 지원, 호출어 세션이 상시 호출어와 함께 백그라운드에서 듣다가 다른 받아쓰기 동안 일시 중지하고 끝나면 재개 (paused/resumed 이벤트); speech.resident 객체, 상시 호출어의 호출어와 동작 읽고 쓰기, 켜고 끄기, 모든 감지 받기에 사용 (3-Macaw Speech 1.6.0 이상 필요) (참조: 프로젝트 문서 > [음성](https://docs.autojs6.com/#/speech))
* `추가` 3-Macaw Speech 플러그인의 상시 호출어를 "스크립트 실행" 으로 설정 가능: 호출어가 감지되면 백그라운드와 잠금 상태에서도 AutoJs6 가 지정한 스크립트를 바로 실행하며, 스크립트는 engines.myEngine().execArgv (keyword, matchedText, arguments, timeMillis, source) 에서 호출어 등의 정보를 읽습니다 (3-Macaw Speech 1.6.0 이상 필요)
* `추가` 파일 관리자 즐겨찾기 추가, 경로 메뉴의 "즐겨찾기" 영역에 자주 쓰는 디렉터리와 파일을 고정 가능: 디렉터리는 누르면 이동하고, 파일은 누르면 목록에서 누른 것과 같이 동작하며, 길게 누르면 이름 바꾸기, 위로 이동, 즐겨찾기에서 제거 가능 (첫 행은 작업 디렉터리로 고정; 최대 50개이며 가득 차면 가장 먼저 추가한 항목을 대체; 경로가 없어진 항목은 회색으로 남음; 즐겨찾기는 설정과 함께 내보냄) (위치: 파일 / 디렉터리 메뉴 > 즐겨찾기에 추가, 경로 메뉴 > 즐겨찾기에 추가)
* `추가` 파일 관리자 최근 항목 추가, 경로 메뉴의 "최근" 영역에 최근 방문한 디렉터리와 연 파일을 표시 (디렉터리와 파일 각각 10개 보관, 펼치기 전에는 5개 표시; 메인 화면의 파일 페이지와 플로팅 창의 스크립트 목록이 기록을 공유하며, 파일 선택 대화상자는 기록하지 않음; 경로가 없어진 항목은 자동으로 제거; 길게 누르면 즐겨찾기에 추가하거나 제거; 기록은 설정과 함께 내보냄) (위치: 설정 > 파일 탐색기 > 최근 항목 기록)
* `추가` 파일 관리자 열 수 설정 추가, 세로 모드와 가로 모드의 파일 목록 열 수를 각각 설정 가능 (자동 또는 1열부터 4열까지, 기본값은 자동; 목록 너비가 높이보다 크면 가로 모드로 처리하며 화면 분할에서도 동일; 열이 좁으면 항목의 버튼이 더보기 메뉴로 이동하고 아이콘, 수정 날짜, 크기 순으로 숨겨지며, 파일 이름은 항상 표시; 메인 화면의 파일 페이지에만 적용되며 파일 선택 대화상자와 플로팅 창의 스크립트 목록은 자동 열 수 유지) (위치: 경로 메뉴 > 열 수, 설정 > 파일 탐색기 > 세로 모드 열 수 / 가로 모드 열 수)
* `수정` RunIntentActivity 에서 file:// 접두사가 없는 로컬 경로로 스크립트를 실행할 때 파일을 처리하지 못하는 문제 _[`issue #587`](http://issues.autojs6.com/587)_
* `수정` app.startActivity / app.intent / app.intentToShell 의 data, action, flags 및 extras 옵션에 런타임에 연결한 문자열 (예: "mqqwpa://im/chat?uin=" + uin) 을 전달하면 무시되거나 오류가 발생하여, 대상 앱이 열리기만 하고 지정한 페이지로 이동하지 못하는 문제 _[`issue #587`](http://issues.autojs6.com/587)_
* `수정` events 모듈의 키 / 터치 / 제스처 / 알림 / Toast 이벤트 리스너가 스크립트 메인 스레드가 아닌 UI 스레드에서 실행되어, 리스너에서 click 을 호출하면 앱이 응답하지 않고 findOne 등 블로킹 메서드가 오류를 일으키는 문제 _[`issue #590`](http://issues.autojs6.com/590)_
* `수정` 홈 화면으로 돌아간 뒤 또는 최근 앱에서 앱으로 돌아간 뒤 currentPackage / currentActivity / currentComponent 가 한동안 이전 앱이나 홈 화면을 반환하는 문제 _[`issue #585`](http://issues.autojs6.com/585)_
* `수정` 리스너 실행 시간이 이벤트가 도착하는 간격보다 길 때 (계속 출력하는 shell.spawn 프로세스의 느린 output 이벤트 리스너, files.batchRename 의 진행 콜백 등) setTimeout / setInterval 타이머가 계속 실행되지 않는 문제
* `수정` Node.js 프로젝트 실행 중 편집기에서 저장한 소스 파일이 실행 종료 후 실행 시작 시점의 내용으로 되돌아가던 문제 (이제 실행이 끝날 때 스크립트가 직접 변경한 파일만 다시 기록하며, 실행 중 외부에서 수정된 파일은 다시 기록하지 않고 로그에 나열)
* `수정` 플러그인 센터와 하위 페이지에서 아이콘을 시작점으로 목록을 스크롤하거나 홈 탭을 전환할 때 길게 누르기 동작이 잘못 실행되는 문제
* `수정` 플러그인 센터에서 새로 설치한 플러그인의 스위치가 자동 활성화가 끝나기 전에 꺼짐으로 표시되고, 이때 AutoJs6 가 종료되면 (강제 중지 또는 시스템에 의한 회수 등) 해당 플러그인이 이후 계속 꺼진 상태로 남는 문제
* `수정` 플러그인 센터에서 플러그인 스위치를 켠 직후 시스템이 AutoJs6을 종료하면 플러그인의 활성화 상태가 저장되지 않던 문제
* `수정` 플러그인 서명을 일시적으로 읽을 수 없을 때 (예: 덮어쓰기 설치 중) 플러그인 센터가 활성화된 플러그인을 영구적으로 비활성화하던 문제
* `수정` 플러그인 센터가 일시적으로 플러그인에 연결하지 못한 후 (예: 시스템이 백그라운드에서 시작된 플러그인 프로세스를 종료한 경우), 스크립트에서 해당 플러그인을 호출하면 "플러그인 센터에서 활성화되지 않음" 오류가 계속 발생하고 플러그인 센터를 다시 열어야만 복구되던 문제 (이제 스크립트 호출 시 먼저 플러그인에 다시 연결하고 응답하면 다시 활성화하며, 여전히 연결할 수 없으면 플러그인 센터가 일시적으로 비활성화했다는 사실과 해결 방법을 안내)
* `수정` pinyin, opencc 등의 모듈에서 플러그인이 설치되어 있고 활성화되어 있지만 연결할 수 없을 때 플러그인이 없다고 보고하던 문제 (이제 사용 가능한 활성화된 플러그인을 찾을 수 없다는 내용과 연결 오류를 함께 표시)
* `수정` 플러그인 업데이트 상세 내용이 앱 언어로 로드되지 않거나 Markdown 형식으로 표시되지 않고, 릴리스 기록 내용이 비어 있거나 버전이 누락되는 문제
* `수정` MCP 서버 스위치를 켠 뒤 시작이 완료되기 전에 끄면 MCP Server 플러그인이 계속 서비스를 실행하고, 이후 AutoJs6 를 다시 시작할 때까지 다시 켜도 매번 시작에 실패하는 문제
* `수정` 3-Stove Agent 가 연결 완료 전에 끊기거나, 압축 파일 탐색 중 로드가 끝나기 전에 돌아가거나, 앱 패키징을 중단했을 때, 플러그인이 그 뒤에 연 세션이 닫히지 않아 AutoJs6 와 해당 플러그인의 연결이 계속 해제되지 않는 문제
* `수정` 3-Stove Agent 플러그인에 설정한 스크립트 디렉터리가 요구 사항에 맞지 않을 때 (디렉터리가 없거나, 공유 저장소 밖에 있거나, 작업 디렉터리의 상위 디렉터리인 경우 등) 첫 연결에서는 이유 없이 15 초 시간 초과만 표시되고, 이미 연결된 상태에서 디렉터리를 변경할 때만 디렉터리가 수락되지 않았다고 표시되는 문제; 이제 연결 요청을 받는 즉시 디렉터리를 검사하여 이유를 플러그인에 돌려주고, 전역 로그에 디렉터리 요구 사항을 기록하며, 작업 디렉터리 자체를 스크립트 디렉터리로 설정해도 더 이상 거부하지 않음 _[`issue #589`](http://issues.autojs6.com/589)_
* `수정` 플러그인을 호출하는 작업이 플러그인 연결이 완료되는 순간 취소되면 (스크립트 중지 등), 이후 AutoJs6 와 해당 플러그인의 연결이 유휴 상태에서도 끊기지 않는 문제
* `수정` 코드 편집기에서 Ace 엔진을 사용할 때 엔진 응답이 느리면 수정 전의 텍스트가 저장되거나 실행될 수 있던 문제 (이제 엔진이 오랫동안 응답하지 않으면 "편집기 엔진이 응답하지 않습니다"를 표시하고 이번 저장 또는 실행을 취소)
* `수정` Android 7.x 에서 코드 편집기가 JsDroidEditor 엔진을 사용할 때 텍스트 영역을 눌러도 소프트 키보드가 나타나지 않던 문제 (편집기를 나갔다가 다시 들어온 경우 포함)
* `수정` 코드 편집기에 저장하지 않은 대량의 수정 내용이 있을 때 백그라운드로 전환하거나 로그 페이지 등 다른 페이지를 열면 앱이 비정상 종료되던 문제
* `수정` Android 17 이상 기기에서 홈 드로어의 서버 모드를 켜면 스위치가 아무 안내 없이 즉시 꺼지는 문제 ("로컬 네트워크" 권한이 없으면 이제 안내가 표시되며, "권한 부여"를 누르고 시스템 안내에 따라 허용하면 켤 수 있음; 일부 시스템에서는 이 권한이 "근처 기기" 아래에 있음)
* `수정` LAN 검색 시작에 실패하면 서버 모드도 켤 수 없던 문제 (이제 한 번만 알리고 서버는 정상적으로 수신 대기)
* `수정` VSCode 플러그인으로 프로젝트를 실행할 때 project.json 에 packageName, versionName 또는 versionCode 가 없는 프로젝트가 잘못된 프로젝트로 판정되어 실행되지 않던 문제
* `수정` 다국어 UI 에서 일부 버튼, 권한, 로그 및 디버깅 문구가 잘못 번역되고, 로그 복원, 서버 모드, 접근성 제한된 설정 및 플러그인 안내 등의 메시지에 번역이 누락된 문제
* `수정` AI 플러그인 (3-Stone AI 등) 을 호출하는 스크립트와 3-Stove Agent 작업이 플러그인 프로세스가 AutoJs6 에 연결되지 않을 때 (예: 시스템의 백그라운드 제한에 막힌 경우) 요청 시간 제한 전체를 기다린 뒤에야 TIMED_OUT 으로 실패하던 문제 (3-Stove Agent 작업은 5 분, 모델 시간 초과로 표시됨); 이제 연결과 모델 카탈로그 조회는 각각 최대 20 초만 기다린 뒤 바로 실패하며, 3-Stove Agent 작업에는 모델 시간 초과 대신 모델 소스를 사용할 수 없음 (이유 PROVIDER_UNREACHABLE) 으로 표시됨 _[`issue #589`](http://issues.autojs6.com/589)_
* `개선` 스크립트가 공식 플러그인이 제공하는 Java 클래스를 사용할 때 해당 플러그인이 설치되지 않았거나, 승인되지 않았거나, 비활성화되었거나, 내보내기를 지원하지 않는 이전 버전이면 오류 메시지 뒤에 해당 설치 또는 활성화 안내를 표시
* `개선` AutoJs6 6.8.0 부터 포함되지 않는 Java 라이브러리 (JavaMail, OpenCC, ML Kit, Jieba Analysis, ICU4J 등) 의 클래스를 스크립트가 사용하면 오류 메시지 뒤에 해당 라이브러리가 더 이상 포함되지 않는다는 안내와, 대체 모듈이 있으면 그 모듈과 필요한 플러그인을 표시
* `개선` runtime.loadDex / loadJar / loadAar 로 파일을 불러온 뒤 Java 패키지 이름을 찾을 때 찾지 못한 이름마다 스택 트레이스를 출력하지 않아, Java 패키지와 클래스에 처음 접근하는 시간이 크게 단축
* `개선` Node.js 및 Bun 스크립트의 recorder 모듈이 녹음을 멈춘 뒤에야 파일을 대상 경로에 저장하여, 취소하거나 실패해도 불완전한 파일이 남지 않음; 오류 시 중지 사유는 recorder-error로 통일
* `개선` ai.agent.status 메서드의 반환값에 reason 속성을 추가하여 3-Stove Agent 에 연결하지 못한 이유 (미설치, 미신뢰, 비활성화됨, 호환되지 않는 버전 등) 를 알려줌; 플러그인에서 보낸 연결 요청을 완료하지 못하면 전역 로그에 이유와 해결 방법을 기록
* `개선` 프로젝트의 메인 스크립트가 프로젝트 루트 디렉터리에 없을 때 (예: project.json 의 main 이 /src/main.js 인 경우), 메인 스크립트에서 상대 경로로 require 한 모듈을 먼저 프로젝트 루트 디렉터리에서 찾고, 없으면 메인 스크립트가 있는 디렉터리에서 찾으며, 둘 다 없으면 오류 메시지에 두 디렉터리를 모두 표시
* `개선` currentPackage / currentActivity 의 접근성 모드가 시스템 창 목록의 포커스 변화를 따름: 이전에 기록된 창으로 포커스가 돌아오면 (홈 화면으로 돌아가기, 최근 앱에서 앱으로 돌아가기, 대화상자를 닫고 페이지로 돌아가기 등) 그 창의 패키지 이름과 Activity 를 즉시 복원하며 창 이벤트가 다시 오기를 기다리지 않음; 처음 나타난 창은 패키지 이름을 먼저 제공하고 Activity 는 창 이벤트가 도착한 뒤 채움 (참조: 프로젝트 문서 > [포그라운드 앱 판정](https://docs.autojs6.com/#/automator?id=%e5%89%8d%e5%8f%b0%e5%ba%94%e7%94%a8%e7%9a%84%e5%88%a4%e5%ae%9a-foreground-app)) _[`issue #585`](http://issues.autojs6.com/585)_
* `개선` auto.registerEvent 리스너 안에서 currentPackage / currentActivity 를 호출하면 결과에 리스너를 트리거한 창 이벤트가 이미 반영됨 (이전에는 바로 앞 이벤트의 결과) _[`issue #585`](http://issues.autojs6.com/585)_
* `개선` 플러그인 센터와 플러그인 설치 마법사가 플러그인 목록을 가져올 때 raw.githubusercontent.com 에 연결할 수 없으면 jsDelivr 미러에서 가져옴; 모든 출처에서 실패하면 이전에 가져온 플러그인 목록을 유지하고 출처별 오류를 표시
* `개선` 플러그인 다운로드가 중단되면 자동으로 다시 시도하고, 그래도 실패하면 HTTP 상태 코드 등 실패 세부 정보를 표시하며 "다운로드 링크 복사", "브라우저로 다운로드", "시스템 다운로드 관리자로 다운로드"를 제공 (다운로드가 끝나면 자동으로 설치를 계속함); 플러그인 설치 마법사의 결과 요약에서도 같은 옵션을 제공
* `개선` 플러그인을 설치하기 전에 설치 패키지의 크기, 패키지 이름, 버전 번호 및 서명을 확인하고, 일치하지 않으면 시스템 설치 화면을 열지 않고 바로 이유를 설명 (다운로드가 불완전하거나 설치된 플러그인과 서명이 다른 경우 등); 설치에 실패하면 시스템이 알려 준 실패 이유를 알기 쉽게 설명
* `개선` 플러그인 센터에서 기기에 설치되어 있지만 플러그인 인덱스에 등록되지 않은 구형 SDK 플러그인 (Auto.js Pro 시절의 플러그인 등) 의 설명 위치에 "[ 알 수 없는 설명 ]" 대신 "[ 구형 SDK 플러그인 ]"을 표시
* `개선` 플러그인 센터에서 비활성화한 플러그인을 스크립트에서 호출할 때의 오류를 "플러그인 센터에서 활성화되어 있지 않습니다" 대신 "플러그인 센터에서 비활성화되어 있습니다"로 표시하여, 연결할 수 없어 플러그인 센터가 일시적으로 비활성화한 경우의 안내와 구분
* `개선` 플러그인 설치 마법사에 기본적으로 켜진 설명 표시 옵션을 추가하고 선택을 저장, 아이콘을 누르면 닫기 버튼만 있는 상세 정보를 표시하고 길게 누르면 아무 동작도 실행하지 않음
* `개선` 플러그인 설치 마법사에서 모든 사전 설정으로 다른 설치 가능한 플러그인을 직접 선택할 수 있으며, 선택을 수동으로 변경하면 "사용자 지정"이 표시되고 설치된 플러그인은 선택된 상태로 잠겨 있음
* `개선` 플러그인 센터 메뉴와 플러그인 설치 마법사에 "6.7에서 6.8로 업그레이드" 옵션을 추가하여 프로젝트 문서의 업그레이드 안내 (플러그인이 제공하게 된 기능과 해당 플러그인, 자주 발생하는 오류의 의미, 플러그인 설치 실패 시 해결 방법 등) 를 열 수 있음
* `개선` settings.categories 및 settings.export 가 공식 플러그인 설정을 지원: categories 는 설치 및 활성화된 공식 플러그인마다 `plugin:<packageName>` 분류를 나열하고 (항목 수, 키 또는 토큰 포함 여부, 현재 사용 가능 여부 포함), export 는 `plugin:<packageName>` 을 지정하여 해당 플러그인의 설정을 내보낼 수 있으며, 분류를 지정하지 않으면 플러그인은 포함되지 않고, 키 또는 토큰을 포함하거나 사용할 수 없는 플러그인은 기록하지 않고 반환값의 skipped 에 남김 (참조: 프로젝트 문서 > [설정](https://docs.autojs6.com/#/settings))
* `개선` 설정 페이지에 "개발자" 분류를 추가하여 이전에 숨겨져 있던 "개발자 옵션" 항목을 표시 ("정보" 페이지에서 앱 아이콘을 길게 눌러도 계속 열 수 있음); 개발자 옵션 페이지를 "스크립트 디버깅", "메모리 진단", "진단 보고서", "JAR 컴파일", "업데이트", "캐시와 초기화"로 다시 분류하고 "AI 서비스 설정" 및 "메일 설정" 항목을 제거 (3-Stone AI 및 3-Stamp Mail 플러그인 자체 화면에서 설정), "GitHub Token" 을 플러그인 센터 설정 > 온라인 플러그인 소스로 이동
* `개선` Android 13 이상에서는 앱 스토어 외의 경로로 설치한 AutoJs6 의 접근성 스위치를 시스템이 제한함 (스위치가 회색으로 바뀌고 "제한된 설정에 의해 관리됨"이 표시되거나, 누르면 "제한된 설정"이 표시됨); 접근성 설정에서 돌아온 뒤에도 서비스가 활성화되지 않았으면 안내 대화상자를 표시하여 "앱 정보" 페이지 오른쪽 위의 "더보기"에서 제한된 설정을 허용하거나 ADB / Shizuku 로 활성화하도록 안내 (설치 또는 업데이트 후마다 최대 한 번만 자동 표시); 접근성 서비스 관리자의 상태 영역에 "제한된 설정" 행을 추가하여 누르면 안내를 다시 볼 수 있음
* `개선` Shizuku 또는 Root 권한이 있으면 시스템에 기록된 실제 상태로 접근성 스위치의 제한 여부를 판단하고, 제한되지 않았으면 안내를 표시하지 않음; 제한된 경우 안내 대화상자에 "Shizuku로 제한 해제" 또는 "Root로 제한 해제" 버튼을 제공하며, 누르면 제한을 해제하고 접근성 서비스를 켬
* `개선` 로그 페이지의 로그를 앱을 다시 시작하거나 백그라운드에서 시스템에 의해 종료된 후에도 볼 수 있으며, 시스템에 의해 종료된 후 돌아오면 목록 위에 "시스템이 백그라운드에서 AutoJs6를 종료하기 전의 로그를 복원했습니다"를 표시 (최근 로그만 유지하며 앱 전용 캐시에 저장되고, 로그를 지우면 함께 삭제됨)
* `개선` 로그 페이지가 시스템에 의해 다시 생성된 후에도 (백그라운드에서 시스템에 의해 회수된 후 돌아온 경우 등) 스크롤 위치, 두 손가락 확대/축소로 조정한 글자 크기, 입력란의 명령을 유지
* `개선` 로그의 "런타임이 회수되지 않았습니다" 경고에 메모리 진단 페이지의 위치 (설정 > 개발자 > 개발자 옵션 > 메모리 진단) 를 표시하며, 해당 경로를 누르면 바로 열림
* `개선` 서버 모드를 켤 수 없을 때 안내 대화상자를 표시: 포트가 사용 중이면 포트 번호, 일반적인 원인 및 "다시 시도" 버튼을 제공하고, 그 외에는 오류 메시지를 표시; 서버 모드 관리자의 상태 영역에 가장 최근 실패 원인을 표시
* `개선` VSCode 플러그인으로 프로젝트를 실행할 때 AutoJs6 가 프로젝트 압축 해제에 실패한 이유를 VSCode 출력에 표시
* `개선` 기본 스크립트 작업 디렉터리 (예: /storage/emulated/0/Scripts) 를 저장소 권한이 있으면 자동으로 생성하여 (실행 시, 권한 부여 후, 파일 관리자가 작업 디렉터리가 없음을 발견했을 때) 더 이상 "디렉터리가 없음" 을 표시하지 않음; 권한이 없으면 파일 관리자에서 필요한 권한을 설명하고 "권한 부여" 버튼을 제공하며, 권한을 부여하고 돌아오면 디렉터리를 만들고 목록을 표시하므로 "디렉터리 접근" 대화상자를 반복해서 열 필요가 없음 (Android 11 이상은 모든 파일 접근 권한, Android 10 이하는 저장소 권한)
* `개선` 파일 관리자의 "디렉터리 접근" 대화상자를 아이콘이 있는 선택 목록으로 변경하고 각 항목에 한 줄 설명과 상태 (현재, 허용됨, 허용 안 됨, Shizuku 미설치, Shizuku 실행 안 됨, Root 감지 안 됨 등) 를 표시; 현재 접근 방식을 강조하고, 사용할 수 없는 항목은 회색으로 표시하며 누르면 이유를 안내; 현재 디렉터리 경로는 별도 행에 표시하며 누르면 복사
* `개선` 파일 관리자 경로 메뉴에서 "저장 공간" 과 "표시 설정" 제목을 없애고, Android/data, Android/obb 와 특권 편집 백업을 기본적으로 접힌 "더보기" 로 옮김 (펼침 상태 기억); "모든 설정" 버튼은 "더보기" 안의 "파일 탐색기 설정" 으로 바뀌어 설정 페이지의 "파일 탐색기" 분류로 바로 이동
* `개선` 파일 관리자가 넓은 화면에서 파일 목록을 여러 열로 표시 (목록 너비가 600dp 이상이면 300dp마다 1열, 최대 4열, 분류 제목은 행 전체를 차지; 화면 회전이나 화면 분할에 따라 열 수를 조정), 경로 메뉴는 너비를 360dp로 제한하고 경로 표시줄 끝쪽에 표시
* `개선` 파일 관리자의 "편집 백업" 을 "특권 편집 백업" 으로 바꾸고 용도 (Shizuku / Root로 편집하기 전에 자동 저장된 사본) 를 설명하며, Shizuku 와 Root 권한이 모두 없으면 경로 메뉴의 항목을 회색으로 표시하고 이유를 안내; 백업 대화상자 상단에 용도와 현재 보존 규칙을 표시

# v6.8.0

###### 2026/11/03 - 일부 기능 플러그인화, 신중하게 업데이트

* `힌트` 일부 내장 기능 (OCR, 바코드 인식, OpenCV, OpenCC, Pinyin, MediaInfo, 터미널 및 오프라인 프로젝트 문서 등)을 독립 플러그인으로 제공하며, 사용 전에 플러그인 센터에서 해당 플러그인을 설치하고 활성화해야 함
* `힌트` Rhino 엔진의 Promise 및 일부 문법 동작이 ECMAScript 사양을 따르도록 변경 (Promise 콜백을 마이크로태스크로 실행, const 변수에 재할당하면 TypeError 발생 등)되어, 이전 동작에 의존하는 스크립트는 조정이 필요할 수 있음
* `힌트` console 요소와 부동 콘솔은 현재 스크립트의 로그를 표시하며, 전역 로그는 globalconsole 요소 또는 로그 페이지에서 확인
* `힌트` 패키징 앱의 대상 SDK가 29에서 37로 변경되며, 공유 저장소 및 로컬 네트워크 접근에는 시스템 요구에 따른 권한이 필요함
* `힌트` 패키징 앱에서 images 등 OpenCV 의존 기능을 사용하려면 패키징 시 OpenCV 플러그인을 선택해야 함
* `추가` 설정 마법사, 처음 사용할 때 권한 요청과 플러그인 설치를 순서대로 완료하며 첫 실행 후 홈 환영 안내에서 진입 가능 (위치: 설정 > 구성 > 설정 마법사)
* `추가` 플러그인 설치 마법사, 공식 플러그인을 분류별로 선택하여 일괄 설치하며 Shizuku/Root/Dhizuku 권한이 있으면 3-Setup Installer 플러그인으로 자동 설치 (위치: 설정 마법사/홈 플러그인 탭의 부동 버튼 메뉴/플러그인 센터 "+" 메뉴)
* `추가` 권한 요청 마법사, 필요한 권한을 선택하여 순서대로 요청하며 "표준"/"최소"/"전체" 기본 구성과 사용자 지정 구성 지원 (위치: 설정 마법사/홈 서랍의 "권한" 그룹 제목 버튼)
* `추가` Rhino 엔진의 class 문법 지원, 필드, 정적 블록, 비공개 멤버, Error/Array/Map 등 내장 타입 상속 및 Java 클래스와 인터페이스 상속 포함 (참조: 프로젝트 문서 > [클래스 문법](https://docs.autojs6.com/#/classSyntax))
* `추가` Rhino 엔진의 async/await 지원, async 함수, async 화살표 함수, async 메서드, async 제너레이터 및 for await 포함 (참조: 프로젝트 문서 > [async/await 및 continuation](https://docs.autojs6.com/#/asyncAwait))
* `추가` Node.js Runtime 및 Bun Runtime 플러그인, Node.js와 Bun 스크립트 및 프로젝트를 실행하며 자동화, 이미지, UI, 파일 등 AutoJs6의 대부분의 스크립트 기능 사용 가능
* `추가` Python Runtime, Lua Runtime 및 QuickJS Runtime 플러그인, Python, Lua 및 QuickJS (JavaScript) 스크립트 실행
* `추가` Java Runtime 및 Kotlin Runtime 플러그인, Java/Kotlin 소스 컴파일 및 실행 (Java는 Android 7+, Kotlin은 Android 8+ 필요)
* `추가` TypeScript Engine 플러그인, TypeScript 파일과 프로젝트를 컴파일하여 실행하며 타입 검사와 UI 모드 TSX 레이아웃 지원, 예약 작업, 바로가기 및 로그 페이지에서도 TypeScript 실행 가능
* `추가` ai 모듈, AI 제공자 플러그인 (3-Stone AI 등)을 통해 로컬 또는 온라인 모델을 호출하며 스트리밍 출력, 영구 세션 및 구조화된 JSON 결과 지원 (참조: 예제 코드 > ai)
* `추가` ai.agent 스크립트 API, 3-Stove Agent 작업 (계획 모드와 백그라운드 작업 포함)을 시작하고 제어하며 스크립트를 에이전트가 호출할 수 있도록 등록 가능 (3-Stove Agent 플러그인 필요) (참조: 예제 코드 > agent)
* `추가` MCP Server 플러그인, MCP 클라이언트로 AutoJs6의 스크립트, 파일 및 장치 조작 기능에 접근 (위치: 홈 서랍/플러그인 센터)
* `추가` compose 모듈, Jetpack Compose로 UI, 부동 창 및 대화상자를 구축하며 코드 편집기에서 3-Block Compose 시각적 디자이너로 UI를 열어 편집 가능 (3-Block Compose 플러그인 필요) (참조: 예제 코드 > 3-Block Compose)
* `추가` speech 모듈, 오프라인 음성 인식, 호출어 감지, 음성 합성, 화자 인식 및 오디오 분석 (3-Macaw Speech 플러그인 필요) (참조: 예제 코드 > 3-Macaw Speech)
* `추가` 3-Shell Terminal 플러그인, 앱에서 터미널을 사용하며 스크립트는 terminal 전역 객체로 터미널 세션 관리 가능 (위치: 홈 서랍/프로젝트 도구 모음/파일 관리자 폴더 메뉴) (참조: 예제 코드 > 터미널)
* `추가` installer 모듈, 앱 설치, 업데이트 및 제거를 수행하며 Shizuku/Root/Dhizuku를 통한 자동 작업 지원 (3-Setup Installer 플러그인 필요) (참조: 프로젝트 문서 > [설치 도구](https://docs.autojs6.com/#/installer))
* `추가` mail 모듈, 메일 송수신, 검색, 첨부 파일 다운로드 및 새 메일 감시 (3-Stamp Mail 플러그인 필요) (참조: 프로젝트 문서 > [메일](https://docs.autojs6.com/#/mail))
* `추가` epub 모듈, 전자책 내용 읽기 및 리더 열기 (3-Folio EPUB 플러그인 필요) (참조: 프로젝트 문서 > [전자책](https://docs.autojs6.com/#/epub))
* `추가` gallery 모듈, 이미지 선택, 보기, 편집 및 변환 (3-Maple Image 플러그인 필요) (참조: 프로젝트 문서 > [갤러리](https://docs.autojs6.com/#/gallery))
* `추가` imgui 전역 객체, Dear ImGui로 부동 창과 전체 화면 UI 구축 (ImGui 플러그인 필요)
* `추가` yolo 모듈, YOLO 플러그인을 통한 객체 감지 (참조: 프로젝트 문서 > [YOLO](https://docs.autojs6.com/#/yolo))
* `추가` files.batchRename 메서드, 찾기 및 바꾸기, 정규 표현식, 카운터, 날짜 등의 규칙으로 파일 이름을 일괄 변경하며 미리보기와 실행 취소 지원 (Batch Rename 플러그인 필요) (참조: 프로젝트 문서 > [파일](https://docs.autojs6.com/#/files))
* `추가` plugins.tools 모듈, 플러그인이 제공하는 도구의 목록 조회 및 호출 (도구를 제공하는 플러그인 필요) (참조: 프로젝트 문서 > [플러그인](https://docs.autojs6.com/#/plugins))
* `추가` images.quantize/quantizeToFile 메서드 및 images.save 등 메서드의 양자화 옵션, PNG 이미지 압축 (Image Quantization 플러그인 필요)
* `추가` flow 모듈 및 waitAsync 전역 메서드, 대기와 작업을 체인 방식으로 구성하며 분기, 반복, 시간 초과, 재시도 및 취소 지원 (참조: 프로젝트 문서 > [흐름](https://docs.autojs6.com/#/flow))
* `추가` smartClick/scrollUntil/typeInto/launchAndWait 등 자동화 메서드 및 waitForIdle/waitForToast 등 대기 메서드, 위젯 클릭, 스크롤 찾기, 텍스트 입력 및 앱 전환 (Flow 체인 호출 지원)
* `추가` select 메서드의 문자열 선택자 문법 지원, 속성, 정규 표현식 및 불리언 조건 조합 가능
* `추가` UiObject 및 위젯 컬렉션의 isStale/waitUntilGone/toJSON/first/last/clickEach 등 메서드, 노드 상태 대기, 직렬화 및 위젯별 작업
* `추가` auto.findWindows/explain/dump 메서드, 조건으로 창 가져오기, 선택자 진단 및 노드 트리 덤프
* `추가` shell.spawn/shizuku.spawn 메서드, 명령을 프로세스로 실행하고 출력을 실시간으로 읽으며 입력 쓰기, 의사 터미널 및 프로세스 종료 지원 (adb 옵션과 shizuku.spawn은 Shizuku, root 옵션은 Root 권한 필요)
* `추가` Shell 생성자의 { cmd, root, adb, pty, env, cwd } 옵션 객체 지원 및 $shell.setDefaultOptions/checkAccess 등 메서드 추가 (Auto.js Pro 호환)
* `추가` settings 모듈, 앱 설정 읽기, 수정 및 분류별 내보내기 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (참조: 프로젝트 문서 > [설정](https://docs.autojs6.com/#/settings))
* `추가` work_manager 모듈, 예약 작업과 브로드캐스트 작업 관리 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (참조: 프로젝트 문서 > [Work Manager](https://docs.autojs6.com/#/workManager))
* `추가` power_manager 모듈, 배터리 최적화 제외 확인과 요청 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (참조: 프로젝트 문서 > [Power Manager](https://docs.autojs6.com/#/powerManager))
* `추가` memory 모듈, 스크립트에서 AutoJs6의 메모리 진단 데이터 (메모리 스냅샷, 회수되지 않은 스크립트 런타임, hprof 힙 덤프 등) 읽기 (참조: 프로젝트 문서 > [메모리](https://docs.autojs6.com/#/memory)) _[`issue #452`](http://issues.autojs6.com/452)_
* `추가` tts 모듈, 텍스트 음성 변환에 사용 (참조: 프로젝트 문서 > [텍스트 음성 변환](https://docs.autojs6.com/#/tts))
* `추가` pangu 전역 객체, 중국어와 서양 문자가 섞인 텍스트의 간격 처리와 검사 (참조: 프로젝트 문서 > [텍스트 간격](https://docs.autojs6.com/#/pangu))
* `추가` colors 모듈의 distance/blend/contrast/harmony 등 메서드 및 colors.theme 객체, 색상 계산, 배색 생성, OKLab/OKLCH 색 공간 변환 및 앱 테마 색상 변경 (참조: 예제 코드 > 이미지와 색상)
* `추가` images.countPointsByColor/getMeanColor 메서드, 일치하는 색상의 픽셀 수와 평균 색상 조회
* `추가` device.getMarketName 메서드 및 device.pageSize 속성 (getter), 기기 마케팅 이름과 시스템 메모리 페이지 크기 가져오기 _[`issue #513`](http://issues.autojs6.com/513)_
* `추가` console.setTimeVisible/setTimeFormat/setColorful/setAvoidStatusBar/setInputVisible 메서드와 대응하는 console.build 옵션
* `추가` runtime.loadAar/loadJarWithR8 메서드, AAR 파일 동적 로드 및 R8 Compiler 플러그인을 통한 JAR 파일 로드 (후자는 실험적)
* `추가` UI 레이아웃에서 프로젝트 res 디렉터리의 문자열, 색상, 스타일, 이미지 등 리소스 지원, 야간 모드, 언어, 화면 방향 등에 따라 한정자 디렉터리 선택 (참조: 프로젝트 문서 > [사용자 인터페이스](https://docs.autojs6.com/#/ui))
* `추가` 네이티브 Android XML 레이아웃에서 더 많은 위젯 속성, ConstraintLayout/CoordinatorLayout 레이아웃 및 Material 구성요소 지원 (참조: 프로젝트 문서 > [Android XML 속성](https://docs.autojs6.com/#/uiAndroidAttributes))
* `추가` ui.useAndroidLayout 메서드, Android 네이티브 레이아웃 요소 지원 활성화
* `추가` UI 모드의 globalconsole 요소로 전역 로그 표시, console 계열 요소에서 제목, 스타일 및 입력란 설정 지원
* `추가` UI 모드 이벤트 리스너의 코루틴 일시 중단 지원 (dialogs.confirm(...).await() 등), 스크립트 프로젝트에서 continuation 기능 활성화 필요 (참조: 프로젝트 문서 > [컨티뉴에이션](https://docs.autojs6.com/#/continuation))
* `추가` sqlite 모듈 데이터베이스 콜백의 onDowngrade 메서드 지원, 데이터베이스 버전 다운그레이드 처리 (참조: 프로젝트 문서 > [SQLite](https://docs.autojs6.com/#/sqlite))
* `추가` "AutoJs6 설정 관리" 페이지, 앱 설정을 분류별로 내보내기/가져오기, 기본값 복원 및 마지막 작업 실행 취소, 자격 증명 암호화 저장과 자동 백업 지원 (위치: 설정 > 구성 > AutoJs6 설정 관리)
* `추가` 바로가기 백업 기능, 홈 화면 바로가기를 자동 보관하며 내보내기/가져오기 및 일괄 복원 지원 (위치: 설정 > 구성 > 바로가기 백업)
* `추가` 접근성 서비스 관리자, 서비스 시작/중지, 캐시 삭제, 자체 검사, 이벤트 감시 및 진단 정보 복사 지원 (위치: 홈 서랍의 접근성 서비스 항목)
* `추가` 파일 관리자의 여러 파일 선택 및 일괄 복사/이동/삭제 지원, 경로 표시줄을 추가하여 상위 폴더 이동, 뒤로/앞으로 및 SD 카드 전환 지원
* `추가` 파일 관리자에서 Shizuku 또는 Root를 통해 제한된 폴더를 탐색하고 파일 편집 가능 (해당 권한 필요, 접근 가능한 범위는 시스템에 따라 다름)
* `추가` 파일 관리자 스크립트 메뉴의 "부동 실행", 부동 도구 모음으로 스크립트 실행/중지, 파일 편집 및 로그 확인 지원
* `추가` 파일 관리자에서 해당 플러그인을 통해 압축 파일 탐색, Markdown/HTML 파일 미리보기, 이미지 보기, 오디오와 동영상 재생 및 전자책 열기 지원
* `추가` 파일 관리자에서 APK/APKS/XAPK/AAB 등 설치 패키지의 정보와 매니페스트 보기 지원
* `추가` 파일 관리자에서 Batch Rename 플러그인을 통해 파일과 폴더 이름을 일괄 변경하며 새 이름 미리보기, 실행 취소 및 이름 변경 기록 지원 (위치: 다중 선택 도구 모음/폴더 메뉴/이름 변경 대화상자의 "더 보기" 메뉴)
* `추가` 파일 관리자 스크립트 메뉴의 "AutoJs4로 실행" 및 "AutoJs4로 실행 후 비교" 옵션, AutoJs4 엔진으로 스크립트를 실행하고 결과 비교 (AutoJs4 Runtime 플러그인 필요)
* `추가` 코드 편집기에서 Ace Editor 플러그인을 통한 Ace 편집기 지원, 코드 완성, 인수 힌트, 호버 문서, 진단 및 단축키 패널 제공, 설정에서 편집기 엔진 선택 가능
* `추가` 코드 편집기 안에서 ui 모드 스크립트의 레이아웃 미리보기 지원, 미리보기의 위젯을 탭하면 해당 소스 코드로 이동 (위치: 도구 모음의 "미리보기" 스위치)
* `추가` 코드 편집기의 하단 로그 패널, 스크립트 시작/중지 및 스택 프레임 소스로 이동 지원 (by [M17764017422](https://github.com/M17764017422)) _[`pr #502`](http://pr.autojs6.com/502)_
* `추가` 코드 편집기의 전용 설정 페이지, 몰입형 전체 화면 모드 및 파일 인코딩 변환 지원, 정보 표시줄에 커서 위치와 인코딩 표시
* `추가` 레이아웃 분석에 검색 표시줄과 "선택자로 복사" 추가, 노드 트리 저장 및 오프라인 분석 지원, "코드 생성"에서 더 많은 대기 방식, 동작 및 Flow 스타일 지원
* `추가` 테마 색상의 사용자 색상 라이브러리 지원, 새로 만들기, 복제, 가져오기/내보내기 및 라이브러리 내 색상 관리 가능
* `추가` 스마트 색상 라이브러리, 야간 모드, 시간대, 일출/일몰, 배터리 잔량 등 상태에 따라 테마 색상을 자동 전환하며 "배경화면 따르기" 등 기본 프리셋 제공
* `추가` 버전 기록의 미리보기, 차이 비교, 수동 스냅샷 및 버전 고정 지원, 휴지통의 일괄 복원 및 내용 미리보기 지원, 두 기능 모두 보존 정책 설정 가능
* `추가` 예약 작업에서 월간/연간/카운트다운 작업 및 반복 종료 조건 지원 _[`issue #294`](http://issues.autojs6.com/294)_ _[`issue #537`](http://issues.autojs6.com/537)_
* `추가` 프로젝트 폴더에서 예약 작업과 브로드캐스트 작업 생성 지원, 브로드캐스트 작업에 "메일 도착 시" 유형 추가 (3-Stamp Mail 플러그인 필요)
* `추가` 홈 서랍의 "화면 색상 추출" 도구 (3-Color Picker 플러그인 필요)
* `추가` 개발자 옵션의 "메모리 진단" 페이지, 메모리 사용량과 종료되었지만 회수되지 않은 스크립트를 보여 주며 hprof 힙 덤프 내보내기 지원 (위치: 개발자 옵션 > 메모리 진단)
* `추가` 개발자 옵션에서 프로세스 종료 기록 보기 지원 (Android 11+), Node.js 스크립트를 중단점으로 디버깅하기 위한 "Node.js 스크립트의 Inspector 사용 허용" 스위치 추가
* `추가` 코드 생성 모델 관리 페이지, 로컬 가져오기, 필요 시 다운로드, 여러 버전 관리 및 공식 모델 업데이트 지원 (위치: 설정 > 접근성 서비스 > 코드 생성 모델)
* `추가` 패키징 앱의 Node.js 프로젝트 및 스크립트 지원, 실행 시 Node.js Runtime 플러그인 필요
* `추가` 패키징 앱에서 빌드 시 TypeScript 프로젝트 컴파일 지원, 컴파일 결과 암호화 가능
* `추가` 패키징 설정에서 로그 표시/숨김 및 런처 바로가기 설정 지원 _[`issue #550`](http://issues.autojs6.com/550)_
* `추가` VSCode 플러그인 연결에서 QR 스캔, 페어링 확인 및 LAN 검색 지원 (VSCode 플러그인 1.1.0+ 필요)
* `추가` VSCode 플러그인에서 원격 파일 관리 및 기기의 스크립트 실행 지원 (VSCode 플러그인 1.1.0+ 필요)
* `추가` 클라이언트 모드와 서버 모드에 연결 관리자 추가, 클라이언트 모드에서 예기치 않은 연결 끊김 후 자동 재연결 지원
* `수정` 스크립트가 끝나거나 일부 페이지를 닫은 후 메모리가 해제되지 않아 반복 실행 시 메모리 사용량이 계속 증가하는 문제 (threads.start, 타이머, WebSocket, webview 위젯 또는 runtime.loadDex를 사용하는 스크립트 등) _[`issue #548`](http://issues.autojs6.com/548)_
* `수정` 최신 버전이 기록한 데이터가 있을 때 (다운그레이드 설치 후 등) AutoJs6와 패키징 앱이 시작 시 충돌하거나 버전 기록 및 휴지통 등 데이터를 열 수 없는 문제
* `수정` Android 14+에서 화면 캡처 권한 요청 시 포그라운드 서비스 시작 이상으로 앱이 충돌할 수 있는 문제 _[`issue #516`](http://issues.autojs6.com/516)_
* `수정` Android 14+에서 화면이 회전하거나 정지된 후 images.captureScreen에서 SecurityException이 발생하는 문제
* `수정` 여러 스레드나 파일에서 OCR을 반복 호출하면 화면 캡처 권한을 여러 번 요청할 수 있는 문제 _[`issue #551`](http://issues.autojs6.com/551)_
* `수정` Paddle OCR 플러그인 서비스가 연결이 끊긴 후 복구되지 않거나 실행 중이 아닐 때 자동으로 깨어나지 않는 문제 _[`issue #515`](http://issues.autojs6.com/515)_ _[`issue #525`](http://issues.autojs6.com/525)_ _[`issue #517`](http://issues.autojs6.com/517)_
* `수정` 일부 시스템 (ColorOS 등)에서 실행 중이 아닌 플러그인에 연결할 수 없어 플러그인 센터에서 수동으로 활성화해야 했던 문제
* `수정` 패키징 앱에서 Paddle OCR과 Rapid OCR을 차례로 사용하면 충돌할 수 있는 문제 및 여러 버전의 Paddle OCR 플러그인을 함께 선택하면 OCR을 사용할 수 없는 문제
* `수정` app.isInstalled/kill 등에서 패키지명 인수를 정상 사용하지 못하는 문제 _[`issue #495`](http://issues.autojs6.com/495)_
* `수정` dialogs.multiChoice의 다중 선택 결과가 잘못 문자열로 변환되는 문제 _[`issue #518`](http://issues.autojs6.com/518)_
* `수정` 반복문 본문의 const 선언이 매 반복마다 다시 할당되지 않는 문제 (for/while 반복문 본문의 `const item = list[i]`가 항상 첫 번째 값을 유지하는 등)
* `수정` Rhino 엔진의 스코프, 인수 변환 및 일부 내장 메서드 (Object.fromEntries, Object.defineProperty 등)의 동작 오류 _[`Rhino #2518`](https://github.com/mozilla/rhino/issues/2518)_
* `수정` Android 7.x에서 Unicode 속성 이스케이프를 사용하는 정규 표현식이 예외를 발생시키는 문제
* `수정` runtime.loadJar가 최신 Java 버전으로 컴파일된 class 파일을 로드하지 못하는 문제 및 Android 7.x에서 runtime.loadDex/loadJar가 실패할 수 있는 문제
* `수정` 코루틴의 await가 거부 시 오류를 발생시키지 않고, 재개 후 다시 일시 중단하면 스크립트가 종료되며, Promise의 wait 메서드가 스크립트 스레드에서 계속 차단되는 문제
* `수정` Root 권한이 없는 기기에서 shell 관련 메서드를 호출하면 멈출 수 있는 문제
* `수정` 스레드 종료 시 스크립트 대화상자가 닫히거나 스크립트 중지 시 하위 스레드가 아직 이미지를 처리 중이면 앱이 충돌할 수 있는 문제
* `수정` 하위 스레드나 타이머가 끝난 후 스크립트가 가끔 자동으로 종료되지 않는 문제 및 setInterval 타이머가 있는 스크립트를 중지할 때 가끔 오류가 발생하는 문제
* `수정` ui.run, threads.disposable, 차단형 대화상자, 제스처 등 메서드가 다른 스레드의 결과를 기다릴 때 가끔 일찍 반환되거나 계속 차단되는 문제
* `수정` 부동 콘솔의 위치와 크기 설정이 호출 순서의 영향을 받는 문제 및 제목 표시줄 드래그가 작동하지 않을 수 있는 문제
* `수정` console.log 등으로 객체나 배열을 출력할 때 문자열 값이 작은따옴표로 감싸지지 않아 Auto.js 4 형식과 다른 문제
* `수정` http 요청의 insecure 옵션으로 이후 요청이 인증서 검증을 건너뛸 수 있는 문제 및 정식 버전의 HTTP 요청이 네트워크 보안 구성에 의해 예기치 않게 차단될 수 있는 문제
* `수정` http.getAsync 등이 반환한 Promise의 then 콜백에서 응답 본문을 읽으면 NetworkOnMainThreadException이 발생하는 문제
* `수정` UI 모드 WebView 위젯의 파일 선택기를 열 수 없는 문제
* `수정` UI 모드 list/grid 위젯의 항목 템플릿 안의 표현식이 현재 항목에 접근하지 못해 목록 항목이 비어 보이는 문제
* `수정` UI 레이아웃에서 RelativeLayout 정렬, paddingHorizontal/paddingVertical, scrollbars 등 속성이 적용되지 않거나 레이아웃 로드에 실패하는 문제 및 UI 스크립트가 분할 화면에서 예기치 않게 종료될 수 있는 문제
* `수정` 선택자의 정규식 인수, contains 계열 선택자 및 결과 수 제한이 잘못 동작하는 문제 및 전역 선택자 메서드가 발생시킨 예외를 try/catch로 잡을 수 없는 문제
* `수정` UiObject#child/parent 등 메서드가 무한 재귀할 수 있고, UiObject#clickBounds가 스크립트 이벤트 루프를 예기치 않게 종료할 수 있으며, findOnUiThread 활성화 시 위젯 검색이 영원히 대기할 수 있는 문제
* `수정` 접근성 서비스 재시작 후 선택자 쿼리가 빈 결과를 반환하고 이벤트 콜백이 작동하지 않는 문제 및 서비스 상태와 시작/중지가 홈 서랍 스위치와 일치하지 않는 문제
* `수정` back 등 작업을 연속으로 수행할 때 접근성 서비스가 예기치 않게 중단될 수 있는 문제 _[`issue #527`](http://issues.autojs6.com/527)_
* `수정` automator 전역 작업을 처음 호출할 때 NullPointerException이 발생할 수 있는 문제 및 제스처의 세로 좌표가 잘못 배율 조정되는 문제
* `수정` 알림 관찰자가 시스템 알림을 토스트로 잘못 보고하고 알림 이벤트를 놓치는 문제
* `수정` currentPackage/currentActivity가 이미 닫힌 창 (시스템 UI나 런처 등)의 패키지 이름과 Activity를 반환할 수 있는 문제 (by [DeanTMaxim](https://github.com/DeanTMaxim)) _[`issue #570`](http://issues.autojs6.com/570)_ _[`pr #571`](http://pr.autojs6.com/571)_
* `수정` images의 일부 메서드가 이미지를 너무 일찍 회수하거나 네이티브 메모리를 누수하거나 잘못된 인수로 앱을 충돌시킬 수 있는 문제
* `수정` images.findImage/matchTemplate/matchFeatures의 일치 결과, 좌표 정밀도 및 정렬 오류와 images.invert/clip 등 메서드의 처리 결과 오류
* `수정` colors.isSimilar/images.detectColor의 hs 알고리즘 결과가 잘못된 문제 및 colors.rgb/rgba가 소수나 백분율 성분을 올바르게 처리하지 못하는 문제
* `수정` 외부 URI, 백그라운드 또는 Tasker에서 스크립트를 실행하면 원래 경로나 확장자가 사라지거나 실행되지 않는 문제 _[`issue #545`](http://issues.autojs6.com/545)_ _[`issue #501`](http://issues.autojs6.com/501)_
* `수정` /sdcard 링크가 없는 기기 (Fire OS 등)에서 인텐트로 /sdcard 경로의 스크립트를 실행하면 파일을 찾지 못하는 문제 (by [djbclark](https://github.com/djbclark)) _[`pr #558`](http://pr.autojs6.com/558)_
* `수정` 파일 관리자, 예약 작업 또는 외부 인텐트에서 실행한 auto 파일이 JavaScript 스크립트로 실행되는 문제
* `수정` 스크립트 프로젝트가 project.json에 지정된 진입점으로 실행되지 않는 문제 및 BOM이 있는 스크립트를 실제 인코딩으로 읽지 않는 문제
* `수정` 외부 URI 가져오기에서 파일 이름 처리가 부적절하여 대상 폴더 밖에 쓰거나 같은 이름의 파일을 덮어쓸 수 있는 문제
* `수정` 파일 관리자가 읽기 실패를 빈 폴더로 표시하고, 페이지로 돌아올 때 깜박이거나 스크롤 위치가 초기화되며, 항목에 회색 배경이 계속 표시되는 문제
* `수정` 버전 기록이나 휴지통에서 복원할 때 기존 내용이 사라질 수 있고, 파일 이동 후 버전 기록이 따라가지 않으며, 다중 사용자 환경에서 접근할 수 없는 문제
* `수정` 페이지가 다시 생성된 후 코드 편집기가 커서, 선택 영역 또는 저장하지 않은 내용을 잃을 수 있는 문제 및 소프트 키보드가 콘텐츠 영역을 가리는 문제
* `수정` 좁은 화면에서 홈 서랍 컨트롤이 잘리는 문제 및 홈 페이지를 닫거나 멀티 터치할 때 앱이 충돌할 수 있는 문제
* `수정` 홈 서랍의 "포그라운드에 있을 때 화면을 켜두세요"에 저장된 값이 유효하지 않으면 홈 페이지가 충돌할 수 있는 문제 (by [djbclark](https://github.com/djbclark)) _[`pr #557`](http://pr.autojs6.com/557)_
* `수정` 부동 버튼 메뉴에 표시되는 최근 앱의 패키지 이름과 Activity 정보 오류 _[`issue #529`](http://issues.autojs6.com/529)_
* `수정` 부동 버튼의 "스크립트 실행" 대화상자를 최소화한 후 복원하지 못할 수 있는 문제 (시험 수정) _[`issue #500`](http://issues.autojs6.com/500)_
* `수정` 플러그인 센터를 새로 고칠 때 설치된 플러그인이 사라지거나, 빈 목록이 표시되거나, 잘못된 변형을 설치할 수 있는 문제 (x86 기기에서 x86_64 패키지를 선택하는 등)
* `수정` 권한 부여나 일시적인 연결 실패 후 플러그인을 활성화하지 못하는 문제 및 Offline Docs 플러그인을 끈 후 다시 활성화할 수 없는 문제
* `수정` AutoJs6 업데이트 후 Shizuku 관련 기능을 처음 사용할 때 Shizuku 서비스를 사용할 수 없다고 보고되는 문제
* `수정` AutoJs6를 강제 중지한 후에도 Shizuku로 시작한 명령 (볼륨 키 감시 등)이 백그라운드에서 계속 실행되며 누적되는 문제 _[`issue #474`](http://issues.autojs6.com/474)_
* `수정` Shizuku 권한만 있을 때 RootAutomator를 만들 수 없는 문제 및 스크립트 녹화 종료 후 입력 이벤트 감시 프로세스가 종료되지 않는 문제
* `수정` 설정의 "'볼륨 올리기' 키로 스크립트 실행 제어" 스위치를 켠 후 앱을 다시 시작해야 적용되는 문제
* `수정` APK 패키징을 취소하면 빌드 실패로 잘못 보고되는 문제 및 서명 인증서 검증과 Android 9-11의 서명 인식 오류
* `수정` 런타임 구성요소가 없는 패키징 앱에서 shell 네이티브 라이브러리가 없어 충돌할 수 있는 문제 및 패키징된 UI 스크립트가 시작 시 가끔 빈 페이지를 표시한 후 종료되는 문제
* `수정` 백그라운드에서 APK를 설치할 때 설치 확인을 계속할 수 없는 문제
* `수정` VSCode 플러그인에서 프로젝트를 저장할 때 삭제된 파일이 기기에 남는 문제 _[`vscode-ext issue #29`](http://vscext-project.autojs6.com/issues/29)_
* `수정` VSCode 플러그인이 프로젝트 압축을 수신할 때 로그 처리로 메모리가 부족해질 수 있는 문제 _[`issue #523`](http://issues.autojs6.com/523)_
* `수정` 끊어진 VSCode 플러그인 연결이 로그 전송을 막아 새 연결이 로그를 받지 못하는 문제 _[`issue #385`](http://issues.autojs6.com/385)_
* `수정` 업데이트 확인 시 기기 ABI 우선순위에 따라 설치 패키지를 선택하지 않는 문제
* `수정` 화면 좌표 변환 (cXy/cYx/setScaleBases) 오류 및 기본 방향이 가로인 기기에서 device.width/height가 서로 바뀌는 문제
* `수정` 시간 제한 없이 호출한 device.keepAwake/keepScreenOn/keepScreenDim의 웨이크 록이 스크립트 종료 후에도 해제되지 않는 문제
* `수정` IntelliJ IDEA/Gradle로 프로젝트를 빌드할 때 모듈 의존성, SDK 및 패키징 템플릿 경로가 잘못 해석되는 문제
* `개선` 필수적이지 않은 구성요소 초기화를 지연하여 앱 시작 속도 향상
* `개선` 앱 시작 시 자동 권한 대화상자 대신 모든 파일 관리 권한이 없으면 홈에서 바로 허용할 수 있는 안내 표시
* `개선` 앱과 패키징 앱의 Android 17 및 16 KB 메모리 페이지 기기 대응
* `개선` 설치 패키지 안의 의존성, 언어 리소스 및 이미지 리소스를 줄여 크기 축소
* `개선` 인터페이스, 예외 메시지 및 엔진 오류 메시지의 다국어 표시 개선
* `개선` 업데이트 확인 시 GitHub REST API로 버전과 설치 패키지 정보 가져오기
* `개선` 앱에 간체 중국어와 영어 릴리스 기록 내장, 다른 언어는 온라인으로 가져와 캐시
* `개선` 오프라인 프로젝트 문서 플러그인화 (Offline Docs 플러그인), 독립 설치 및 업데이트 지원
* `개선` 패키징 템플릿 플러그인화 (APK Builder Template 플러그인), 패키징 시 템플릿 호환성 검사
* `개선` ML Kit OCR/ML Kit Barcode/Rapid OCR/OpenCV/Image Quantization 관련 기능 플러그인화
* `개선` OpenCC/Pinyin/Pinyin4j/MediaInfo 관련 기능 플러그인화
* `개선` APK 설치에 3-Setup Installer 플러그인의 설치 대화상자를 사용하고 플러그인을 사용할 수 없으면 시스템 설치 프로그램을 사용하며, APKS/XAPK 등 분할 APK 컨테이너는 이 플러그인이 있어야 설치 가능
* `개선` 플러그인 센터의 온라인 설치와 업데이트, 변형 선택, 정렬, 플러그인 설정 및 릴리스 기록 표시 개선, 목록 로드 및 새로 고침이 더 매끄럽게 동작
* `개선` 공식 플러그인은 설치 후 기본적으로 활성화되며 테마 색상, 야간 모드 및 언어가 AutoJs6 설정을 따름
* `개선` 플러그인 센터에서 새로 설치한 플러그인을 임시로 상단에 고정하고 "새로 설치됨" 또는 "활성화 실패"로 표시
* `개선` 홈 플러그인 탭의 부동 버튼 메뉴에서 설치 마법사와 플러그인 라이브러리를 먼저 표시하고, 부동 버튼을 길게 누르면 플러그인 센터로 이동
* `개선` Rhino 엔진을 업스트림과 동기화하여 new.target, Uint8Array의 Base64/Hex 변환 등 새 기능을 지원하고 스크립트 시작 효율과 호환성 향상
* `개선` Rhino 엔진의 구조 분해, 전개, 선택적 체이닝, Proxy/Reflect, BigInt 및 블록 수준 함수 선언 등의 동작이 ECMAScript 사양을 따름
* `개선` 전역 Promise를 Rhino 내장 구현으로 통일하고 Promise.any/withResolvers/try 메서드를 추가하며, 처리되지 않은 거부는 콘솔에 오류로 출력
* `개선` 내장된 com.stardust 호환 클래스 사본을 제거하고 com.stardust 접두사로 참조하는 클래스 이름을 AutoJs6의 같은 이름 구현으로 매핑 (참조: 프로젝트 문서 > [AutoJs4 런타임](https://docs.autojs6.com/#/autojs4Runtime))
* `개선` 파일 로그를 내장 구현으로 변경하며, 문서화된 설정과 일반적인 PatternLayout 형식을 유지하고 다른 Log4j API는 제공하지 않음
* `개선` ocr은 기본적으로 설치된 엔진을 ML Kit/Paddle/Rapid 순서로 자동 선택하며, Paddle 엔진은 언어별 (profile) 플러그인 선택과 텍스트 방향 분류용 useCls 옵션 지원
* `개선` pinyin/pinyin4j/opencc 모듈의 사용자 지정 발음 사전, 여러 로마자 표기 방식, 일괄 변환 및 체인 변환 지원
* `개선` images.matchTemplate/matchFeatures 등 메서드가 더 많은 인수를 지원하고 다중 지점 색상 찾기, 템플릿 매칭 및 특징 매칭의 속도와 정확도 향상
* `개선` images.captureScreen이 화면이 정지된 상태에서도 프레임을 제때 갱신하고, images.requestScreenCapture가 전체 화면 공유만 요청하여 Android 14+에서 단일 앱을 선택했을 때 스크린샷과 좌표가 어긋나지 않도록 개선
* `개선` runtime.loadJar에서 DEX Compiler 플러그인을 통한 JAR 파일 로드 지원 (실험적, 기본적으로 꺼짐)
* `개선` KeyCode 메서드의 인수 호환성을 높이고 Shizuku 권한으로 키 코드 전송 지원 _[`issue #492`](http://issues.autojs6.com/492)_
* `개선` shell 함수의 adb 옵션 지원, Shizuku를 통해 명령 실행 (Auto.js Pro 호환)
* `개선` 접근성 서비스의 Shizuku 자동 활성화 지원
* `개선` device.getAndroidId의 useSystemId 인수 지원, Android 8.0+에서 Shizuku/Root를 통해 시스템 값 가져오기
* `개선` console.rawInput/input 메서드를 복원하여 콘솔 입력 표시줄로 텍스트를 읽거나 표현식을 평가 가능
* `개선` 부동 콘솔의 통합 작업 메뉴, 크기와 시간, 색상, 글자 크기 및 투명도 설정 지원
* `개선` media.playMusic의 포그라운드 재생, 오디오 포커스 및 알림 표시줄 제어 지원
* `개선` 네이티브 Android XML 레이아웃에서 적용할 수 없는 속성은 건너뛰고 콘솔에 경고를 출력하여 레이아웃 전체 로드 실패 방지
* `개선` 코드 편집기의 테마 배색과 메뉴 레이아웃을 통일하고 파일을 열 때 표시 속도를 높였으며, 스크립트 실행 후 실행 버튼이 중지 버튼으로 전환
* `개선` 파일 관리자의 파일 미리보기와 플러그인 작업 진입점을 통일하고 목록을 새로 고칠 때 스크롤 위치 유지
* `개선` 버전 기록의 중복 스냅샷을 방지하고 휴지통에서 새 경로로 복원할 때 버전 기록도 함께 이동
* `개선` 레이아웃 분석 계층 보기의 속성 요약, 상위 강조 표시 및 상위 위젯 단계별 선택 지원
* `개선` 홈 서랍의 "컴퓨터에 연결" 그룹 이름을 "원격 연결"로 변경
* `개선` 부동 버튼과 관련 창이 앱 언어와 야간 모드를 따름
* `개선` 기본 색상 라이브러리의 밝은 창 배경과 어두운 창 배경을 "배경색" 한 항목으로 통합하고 자동 따르기 또는 자동 반전을 선택 가능, 업그레이드 전의 선택은 유지
* `개선` VSCode 플러그인 연결에 하트비트 감지와 데이터 길이 검증 추가 _[`issue #333`](http://issues.autojs6.com/333)_ _[`issue #523`](http://issues.autojs6.com/523)_
* `개선` VSCode 플러그인에서 저장하는 파일을 상대 디렉터리 구조대로 작업 디렉터리에 저장 가능 _[`vscode-ext issue #37`](http://vscext-project.autojs6.com/issues/37)_
* `개선` 예제 코드에 3-Block Compose, 음성, 자동화 흐름, 콘솔 상호작용 및 전자책 작업 예제 추가
* `개선` Gradle 빌드에서 Kotlin/KSP/AGP/R8 호환 버전을 동적으로 맞추고, 플랫폼 호환 데이터를 AutoJs6-Gradle-Platform-Versions 프로젝트로 이전
* `의존성` Android AXML 모듈화
* `의존성` Android ARSC Editor 모듈화
* `의존성` APK Signer 모듈화
* `의존성` APK Verifier 모듈화
* `의존성` ARSCLib 버전 1.3.8 모듈화
* `의존성` Image Quantization 버전 2.17.0 모듈화
* `의존성` OpenCV 버전 4.8.0 모듈화
* `의존성` juniversalchardet 버전 2.0.4 추가
* `의존성` AndroidX AsyncLayoutInflater 버전 1.1.0 추가
* `의존성` AndroidX Test Ext JUnit 버전 1.3.0 추가
* `의존성` ZXing Android Embedded 버전 4.3.0 추가
* `의존성` Android Hidden API Bypass 버전 6.1 추가
* `의존성` NDK 버전 28.2.13676358 및 CMake 버전 3.22.1 추가
* `의존성` Desugar JDK Libs 버전 2.1.5를 Desugar JDK Libs NIO 버전 2.1.5로 교체
* `의존성` Android SDK 버전 36 -> 37 업그레이드
* `의존성` Gradle 9 버전 9.4.0 -> 9.7.1 업그레이드
* `의존성` AndroidX Lifecycle 버전 2.6.2 -> 2.9.4 업그레이드
* `의존성` AndroidX SavedState 버전 1.2.1 -> 1.3.2 업그레이드
* `의존성` AndroidX Emoji2 버전 1.3.0 -> 1.4.0 업그레이드
* `의존성` AndroidX Window 버전 1.0.0 -> 1.5.0 업그레이드
* `의존성` Rhino 버전 2.0.0-SNAPSHOT으로 업그레이드 (업스트림 스냅샷 2025/12/22 -> 2026/10/31)
* `의존성` Android Annotations 버전 4.8.0 제거
* `의존성` Android dx 버전 1.14 제거
* `의존성` AndroidX AppCompat (Legacy) 버전 1.0.2 제거
* `의존성` AndroidX MultiDex 버전 2.0.1 제거
* `의존성` Apache Commons Lang3 버전 3.18.0 제거
* `의존성` APK Parser 로컬 모듈 제거
* `의존성` Commons IO 버전 2.8.0 제거
* `의존성` Flexmark Java HTML to Markdown 버전 0.64.8 제거
* `의존성` GitHub API 버전 1.306 제거
* `의존성` Glide KSP 버전 5.0.5 제거
* `의존성` ICU4J 버전 77.1 제거
* `의존성` Jackson DataBind 버전 2.13.4.2 제거
* `의존성` Jaredrummler Android Device Names 버전 2.1.1 제거
* `의존성` JavaMail for Android 로컬 라이브러리 제거
* `의존성` JCIP Annotations 버전 1.0 제거
* `의존성` Jieba Analysis 버전 1.0.3-SNAPSHOT (modified) 제거
* `의존성` JUnit Jupiter 버전 5.13.4 제거
* `의존성` Log4j 버전 1.2.17 제거
* `의존성` Android Logging Log4j 버전 1.0.3 제거
* `의존성` MLKit Barcode Scanning 버전 17.3.0 제거
* `의존성` MLKit Text Recognition Chinese 버전 16.0.1 제거
* `의존성` OpenCC 버전 1.2.2 제거
* `의존성` Pinyin4j 버전 2.5.1 제거
* `의존성` Rapid OCR 로컬 라이브러리 제거
* `의존성` Retrofit2 Converter Gson 버전 3.0.0 제거
* `의존성` Retrofit2 Kotlin Coroutines Adapter 버전 0.9.2 제거
* `의존성` Spongy Castle Prov 버전 1.58.0.0 제거
* `의존성` Tiny Sign 버전 0.9 제거

# v6.7.0

###### 2026/03/14

* `추가` 플러그인 센터 기능, 플러그인 설치/제거/업데이트 등의 작업 지원 (진입: 홈 서랍 버튼/홈 탭)
* `추가` 설정 페이지의 런처 바로가기에 "플러그인" 옵션 추가, 바로가기를 통해 플러그인 센터 페이지로 이동 가능
* `추가` 버전 기록 기능, 편집 가능한 파일의 기록 버전 보기/복원 지원 (진입: 홈 서랍 버튼/파일 관리자 메뉴/코드 편집기 메뉴)
* `추가` 코드 편집기의 "다기능 키보드" > "기호 설정" 메뉴, 기호 편집 및 구성 단위 생성/가져오기/내보내기 지원
* `추가` 휴지통 기능, 삭제된 파일/폴더 보기/복원 지원 (진입: 홈 서랍 버튼)
* `추가` Paddle OCR (PP-OCRv5) 플러그인, 광학 문자 인식용
* `추가` cvt 모듈, 데이터 단위 변환용 (프로젝트 문서 > [단위 변환](https://docs.autojs6.com/#/cvt) 참조)
* `추가` cvt.bytes 메서드, 바이트 데이터 단위 변환용 (프로젝트 문서 > [단위 변환](https://docs.autojs6.com/#/cvt) 참조)
* `추가` fmt 모듈, 데이터 포맷팅용 (프로젝트 문서 > [포맷팅](https://docs.autojs6.com/#/fmt) 참조)
* `추가` fmt.bytes 메서드, 바이트 데이터 포맷팅용 (프로젝트 문서 > [포맷팅](https://docs.autojs6.com/#/fmt) 참조)
* `추가` zip 모듈, 파일 압축 및 해제 작업용 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (프로젝트 문서 > [Zip](https://docs.autojs6.com/#/zip) 참조)
* `추가` mediainfo 모듈, 미디어 파일의 상세 정보 보기용 (프로젝트 문서 > [미디어 정보](https://docs.autojs6.com/#/mediainfo) 참조)
* `추가` s13n.bytes 메서드, 바이트 데이터 표준화용 (프로젝트 문서 > [표준화](https://docs.autojs6.com/#/s13n) 참조)
* `추가` app.isDualInstalled 메서드, 듀얼 앱 설치 여부 확인용 (Shizuku 또는 Root 권한 필요) _[`issue #450`](http://issues.autojs6.com/450)_
* `추가` device.getSharedDeviceId 메서드, 앱 간 통합 공유 디바이스 ID 획득용 _[`issue #455`](http://issues.autojs6.com/455)_
* `추가` device.setPointerLocation 등 Toggleable 계열 메서드, 포인터 위치 시스템 설정 항목 설정 또는 조회용 _[`issue #381`](http://issues.autojs6.com/381)_
* `추가` dialogs.build 메서드가 textAllCaps/(positive/negative/neutral)TextAllCaps 옵션 인자를 지원하여 버튼 텍스트의 전체 대문자 여부를 제어 가능
* `추가` images.loadAsync 메서드, 네트워크 이미지 리소스 비동기 획득용 _[`issue #327`](http://issues.autojs6.com/327)_
* `추가` ui.getNavigationBarHeight 메서드/navigationBarHeight 속성 (getter), 내비게이션 바 높이 획득용 _[`issue #456`](http://issues.autojs6.com/456)_
* `추가` ui.getVisible(Status/Navigation)BarHeight 메서드/visible(Status/Navigation)BarHeight 속성 (getter), 상태 표시줄/탐색 표시줄의 보이는 높이 조회 _[`issue #456`](http://issues.autojs6.com/456)_
* `추가` http.put/del(ete)/head 메서드, 여러 유형의 HTTP 요청 전송
* `추가` http.getAsync/postAsync/requestAsync 등의 메서드, 네트워크 요청 비동기 전송용 _[`issue #423`](http://issues.autojs6.com/423)_
* `추가` http 모듈의 요청 관련 메서드에서 얻는 body 객체에 stream/saveToFile/close 등의 메서드 추가 _[`issue #452`](http://issues.autojs6.com/452)_
* `추가` http 모듈의 요청 관련 메서드가 캐시 제어 옵션 인자 (cacheBody/bodyCacheThresholdBytes) 지원
* `추가` http 모듈의 요청 관련 메서드가 비보안 옵션 인자 (isInsecure/insecure) 지원, 인증서 관련 예외 무시에 사용 가능 _[`issue #417`](http://issues.autojs6.com/417)_
* `추가` http 모듈의 요청 관련 메서드가 options.client 옵션 지원, OkHttpClient.Builder (followRedirects 등) 설정 가능 _[`issue #454`](http://issues.autojs6.com/454)_
* `추가` auto.state 속성 (getter) 및 shizuku.state 속성 (getter), 접근성 서비스 상태 및 Shizuku 서비스 상태 획득용
* `추가` UiObject#isShifted 메서드, 컨트롤 위치 변화 감지용 _[`issue #469`](http://issues.autojs6.com/469)_
* `추가` UiObject#snapshot 메서드, 컨트롤의 현재 상태 캡처용 _[`issue #469`](http://issues.autojs6.com/469)_
* `추가` 등가 계열 선택기 (UiSelector#id/text/...) 및 포함 계열 선택기 (UiSelector#xxxContains) 가 정규식 인자를 지원
* `추가` 선택기의 정규식 인자가 플래그 (i, m, s, u) 를 지원
* `추가` runtime.(set/is)JavaPrimitiveWrap 메서드, Java 원시 타입 래핑 전략 설정 또는 조회용 _[`issue #435`](http://issues.autojs6.com/435)_
* `추가` autojs.restart/exit 메서드, AutoJs6 재시작/종료 및 재시작 후 지정 스크립트 실행 지원 _[`issue #460`](http://issues.autojs6.com/460)_
* `추가` engines.myEngine().getStartTime() 메서드, 스크립트 엔진 시작 타임스탬프 획득용 _[`issue #449`](http://issues.autojs6.com/449)_
* `추가` crash 전역 메서드, 크래시 보고 페이지 테스트용
* `추가` structuredClone 전역 메서드, JavaScript 객체의 깊은 복사용 ( [MDN](https://developer.mozilla.org/zh-CN/docs/Web/API/Window/structuredClone) 참조)
* `추가` 정규식이 lookbehind 문법을 지원 _[`issue #464`](http://issues.autojs6.com/464)_
* `추가` 파일 관리자에 "이동 대상" 및 "복사 대상" 메뉴 항목 추가, 작업 중단 및 진행 상태 표시 지원
* `추가` 홈 서랍에 "포인터 위치" 도구 추가
* `추가` 홈 서랍에 "모든 파일 관리 권한" 스위치 추가
* `추가` 홈 서랍의 "백그라운드에서 화면 표시" 스위치 (Xiaomi/Vivo 장치용)
* `추가` 설정 페이지에 "Java 원시 타입 래핑" 설정 옵션 추가 _[`issue #435`](http://issues.autojs6.com/435)_
* `추가` 설정 페이지에 "예약 작업 스케줄링 엔진" 설정 옵션 추가, AlarmManager/WorkManager/JobScheduler 지원 _[`issue #457`](http://issues.autojs6.com/457)_ _[`issue #434`](http://issues.autojs6.com/434)_ _[`issue #449`](http://issues.autojs6.com/449)_ _[`issue #388`](http://issues.autojs6.com/388)_ _[`issue #378`](http://issues.autojs6.com/378)_ _[`issue #163`](http://issues.autojs6.com/163)_ _[`issue #53`](http://issues.autojs6.com/53)_ _[`issue #21`](http://issues.autojs6.com/21)_
* `추가` 설정 페이지에 "앱 런처 아이콘" 설정 옵션 추가, 적응형 아이콘/투명 배경 아이콘 지원 _[`issue #405`](http://issues.autojs6.com/405)_
* `추가` 설정 페이지의 "재시작 정책", 홈 서랍 재시작 버튼의 빠른 재시작 사용 여부 설정
* `추가` 설정 페이지에 "화면 캡처 권한 요청 지연" 설정 옵션 추가, 권한 요청 창이 화면을 가리는 문제 방지
* `추가` 패키징 앱이 부팅 시 자동 실행을 지원하고, 설정 페이지에 스위치 추가
* `추가` 패키징 앱이 앱 바로가기 (로그 페이지/설정 페이지) 지원
* `추가` 앱 패키징 설정 페이지에 실행 취소/다시 실행/저장 버튼 추가
* `추가` 패키징 설정 페이지에서 구성 생성/수정/삭제/가져오기/내보내기 지원 _[`issue #483`](http://issues.autojs6.com/483)_
* `추가` Scrapers 도구 (run-scrapers.mjs), Gradle 빌드 데이터 및 README 공통 데이터/템플릿 자동 갱신
* `추가` Gradle Wrapper 전환 도구 (gradle-wrapper-switcher), 로컬 Gradle 메이저 버전 (예: Gradle 8.x 및 Gradle 9.x) 전환용
* `수정` notice 메서드의 인자 개수 및 타입 제한 오류 _[`issue #462`](http://issues.autojs6.com/462)_
* `수정` ui.R 속성 (getter) 을 정상적으로 사용할 수 없는 문제
* `수정` ui.post 메서드의 콜백 인자에서 예외가 발생할 때 조용히 실패할 수 있는 문제
* `수정` isJavaClass/isJavaPackage 등의 전역 메서드가 무효인 문제
* `수정` timers.keepAlive 메서드의 timeout 인자 기능이 무효인 문제
* `수정` floaty.window/rawWindow 메서드가 문자열 인자를 받을 수 없는 문제 _[`issue #467`](http://issues.autojs6.com/467)_
* `수정` 잘못된 컨텍스트가 전달되어 floaty.rawWindow 에서 일부 컨트롤 표시가 비정상적인 문제
* `수정` util.isString 메서드가 무효인 문제
* `수정` util.class[Name]/getClass[Name] 이 잘못된 결과를 반환할 수 있는 문제
* `수정` util.java.array 가 Boolean 등의 타입 인자를 정상적으로 사용할 수 없는 문제
* `수정` threads.disposable() 가 반환한 객체가 데이터 접근 시 예상치 않게 박싱될 수 있는 문제 _[`issue #435`](http://issues.autojs6.com/435)_
* `수정` console.build 메서드를 여러 번 호출할 때 로그 플로팅 창의 스타일 옵션이 정상적으로 초기화되지 않는 문제
* `수정` console.build 메서드의 (title/content)BackgroundColor 옵션이 투명도 또는 착색 옵션을 덮어쓰는 문제 _[`issue #458`](http://issues.autojs6.com/458)_
* `수정` 서버 모드 연결 시 화면 회전이나 언어 전환 등 Activity 재생성으로 VSCode 콘솔에 로그를 출력하지 못하는 문제 _[`issue #385`](http://issues.autojs6.com/385)_
* `수정` console/toast 등의 메서드가 Java Double 을 표시할 때 끝의 0 이 사라질 수 있는 문제
* `수정` console/toast 등의 메서드로 BigInt 데이터 타입을 표시할 수 없는 문제
* `수정` toast가 Toast 인스턴스의 강한 참조를 유지하여 메모리 누수를 일으킬 수 있는 문제
* `수정` 일부 전역 객체가 JavaScript 프로토타입 속성과 메서드를 잃을 수 있는 문제
* `수정` XML 문법에서 JavaScript 식을 속성값으로 사용할 때 this 객체의 참조 대상이 잘못될 수 있는 문제
* `수정` dialogs.build 메서드의 linkify 옵션 인자 기능이 무효인 문제
* `수정` dialogs.build 메서드가 객체 인자의 원본 데이터를 손상시킬 수 있는 문제
* `수정` canvas 요소 컨트롤의 setMaxFps 메서드 내부 프레임레이트 계산 오류
* `수정` images.concat 메서드에서 세로 방향 결합 시 너비 계산값이 잘못되는 문제
* `수정` images.requestScreenCapture 메서드 호출 시 사용자가 권한 부여를 취소하면 앱이 크래시할 수 있는 문제
* `수정` images.captureScreen 메서드로 얻은 스크린샷에 방향 오류 또는 검은 여백이 생길 수 있는 문제 _[`issue #337`](http://issues.autojs6.com/337)_
* `수정` images 관련 일부 메서드에서 영역 인자 사용 시 1 이 잘못해서 백분율로 해석되는 문제
* `수정` images 관련 일부 메서드에서 예외 발생 시 oneShot 플래그 기능이 무효가 되는 문제 _[`issue #372`](http://issues.autojs6.com/372)_
* `수정` images 관련 일부 메서드에서 메모리 누수가 발생할 수 있는 문제 _[`issue #372`](http://issues.autojs6.com/372)_
* `수정` images.save 및 ImageWrapper#saveTo 메서드에서 전달된 경로가 존재하지 않을 때 파일을 정상적으로 쓸 수 없는 문제
* `수정` ImageWrapper#recycle 메서드의 이미지 리소스 회수 기능이 무효인 문제
* `수정` ocr 의 일부 오버로드 메서드가 정상적으로 동작하지 않을 수 있는 문제
* `수정` ocr.detect 메서드로 얻은 결과가 ocr.mode 와 일치하지 않을 수 있는 문제 _[`issue #468`](http://issues.autojs6.com/468)_
* `수정` 일부 장치에서 ML Kit OCR을 정상 초기화하지 못하는 문제 (시험 수정) _[`issue #8`](http://issues.autojs6.com/8#issuecomment-3117061768)_
* `수정` auto.registerEvent 로 등록된 접근성 서비스 이벤트가 다른 스크립트에 의해 잘못 정리되는 문제 _[`issue #466`](http://issues.autojs6.com/466)_ _[`issue #343`](http://issues.autojs6.com/343#issuecomment-3263953918)_
* `수정` Android 10 에서 UiObject#child 메서드가 ArrayIndexOutOfBoundsException 을 발생시킬 수 있는 문제 _[`issue #416`](http://issues.autojs6.com/416)_
* `수정` 내장 모듈 메서드 호출 시 Rhino 컨텍스트가 일치하지 않을 수 있는 문제
* `수정` 스크립트가 많은 플로팅 창을 만든 뒤 종료될 때 창이 남을 수 있는 문제
* `수정` 프로젝트 실행 시 project.json 의 설정 인자가 정상적으로 파싱되지 않을 수 있는 문제
* `수정` 프로젝트 패키징 시 project.json 의 excludedDirs 설정 인자가 설정 파일 파싱 실패를 유발하는 문제 _[`issue #428`](http://issues.autojs6.com/428)_
* `수정` 패키징 앱이 Paddle OCR 및 Rapid OCR 기능을 정상적으로 사용할 수 없는 문제
* `수정` 패키징 앱 설정 파일 project.json 의 key 값이 예상치 않게 변경될 수 있는 문제
* `수정` 앱 패키징 설정 페이지에서 "필요한 권한" 목록을 스크롤할 때 체크박스 아이콘이 깜빡일 수 있는 문제
* `수정` Android 7.x 에서 패키징 기능이 정상적으로 동작하지 않을 수 있는 문제
* `수정` 스크립트 프로젝트 설정 파일 저장 시 원래 키 이름이 변경될 수 있는 문제
* `수정` 스크립트 프로젝트 설정 파일 내 빌드 버전 번호 또는 빌드 시간이 큰 숫자일 경우 앱이 크래시할 수 있는 문제
* `수정` ImageReader 를 자주 가져오거나 재구성할 때 버퍼에 사용 가능한 프레임이 일시적으로 없어 앱이 크래시할 수 있는 문제
* `수정` 입력 이벤트 관찰자 InputEventObserver 가 앱 시작 시 눈에 띄는 버벅임을 유발할 수 있는 문제
* `수정` Shizuku 사용자 서비스 프로세스가 정상적으로 종료되지 않아 프로세스가 누적되는 문제 _[`issue #474`](http://issues.autojs6.com/474)_
* `수정` 릴리스 기록 페이지에서 일부 시스템은 폰트 차이로 인해 통계 데이터가 불완전하게 표시되는 문제
* `수정` 일부 기기에서 파일 관리자의 기능 버튼 클릭 이벤트가 정상적으로 발생하지 않는 문제 (시험 수정) _[`issue #465`](http://issues.autojs6.com/465)_
* `수정` 파일 관리자 검색 결과 표시 후 뒤로가기 버튼을 누르거나 탭을 전환하면 앱이 크래시할 수 있는 문제
* `수정` 파일 관리자에서 프로젝트 폴더 삭제 후 UI 가 자동으로 새로고침되지 않는 문제
* `수정` 일부 기기에서 코드 편집기의 빈 줄이 사각형 문자로 표시되는 문제 (시험 수정)
* `수정` 코드 편집기에서 소프트 키보드가 텍스트 내용을 가릴 수 있는 문제
* `수정` 코드 편집기가 읽기 전용 모드에서도 내용을 편집할 수 있는 문제
* `수정` 코드 편집기가 읽기 전용 모드에서 제목 영역 및 일부 메뉴 항목을 클릭하면 앱이 크래시하는 문제
* `수정` 코드 편집기에서 큰 파일을 불러오면 앱이 크래시할 수 있는 문제 (시험 수정)
* `수정` 코드 편집기가 새 파일을 자동으로 열 때 기능 버튼 상태 초기화가 비정상적인 문제
* `수정` 코드 편집기에서 파일 편집 중 백그라운드로 전환하면 앱이 크래시할 수 있는 문제
* `수정` Android 15+ 에서 코드 편집기의 fx 버튼을 눌러도 모듈 함수 빠른 패널이 표시되지 않는 문제 (시험 수정)
* `수정` ErrorDialogActivity 가 정상적으로 시작되지 않거나 짧은 시간 내 자동으로 사라질 수 있는 문제 _[`issue #479`](http://issues.autojs6.com/479)_ _[`issue #471`](http://issues.autojs6.com/471)_ _[`issue #414`](http://issues.autojs6.com/414)_ _[`issue #340`](http://issues.autojs6.com/340#issuecomment-2973485826)_
* `수정` Canvas 생성자가 받아들이는 인자 타입 오류 _[`issue #402`](http://issues.autojs6.com/402)_
* `수정` 크래시 보고 페이지에서 상세 정보 복사 기능이 무효인 문제
* `수정` Android 16+ 에서 사용자 정의 뒤로가기 로직이 무효가 되어 뒤로가기 동작이 비정상적인 문제
* `수정` 작업 패널의 목록 항목이 자주 바뀌면 앱이 크래시할 수 있는 문제
* `수정` "3버튼" 제스처 내비게이션 사용 시 내비게이션 바 전경색이 야간 모드와 비정상적으로 연관되는 문제
* `수정` APK 파일 형식 정보 대화상자에서 앱 이름 및 SDK 정보를 얻지 못할 수 있는 문제
* `수정` 클라이언트 모드 연결 시, 짧은 시간 안에 연결 해제 후 다시 연결하면 핸드셰이크 타임아웃이 발생하고 재연결이 어려워지는 문제
* `수정` 클라이언트 모드 연결 시, 화면 회전이나 언어 전환처럼 Activity 재생성을 유발하는 작업 때문에 AutoJs6 가 항상 연결을 다시 구성하는 문제
* `수정` VSCode 플러그인 연결 시 여러 방식으로 동시에 연결하면 로그 출력 수가 배로 증가하는 문제
* `수정` 레이아웃 분석 페이지에서 컬렉션형 컨트롤에 대해 코드 생성이 실패할 수 있는 문제 (시험 수정) _[`issue #328`](http://issues.autojs6.com/328)_
* `수정` 설정 페이지의 "'볼륨 작게' 키로 녹화 제어" 스위치 기능이 무효인 문제 _[`issue #480`](http://issues.autojs6.com/480)_
* `수정` Xiaomi 기기에서 "다른 앱 위에 표시" 스위치가 잘못된 설정 페이지로 이동하는 문제
* `수정` 녹화 스크립트의 생성 코드에서 좌표값이 실제 화면 픽셀 값과 일치하지 않을 수 있는 문제 _[`issue #480`](http://issues.autojs6.com/480)_
* `수정` 스크립트 녹화로 생성된 코드 파일의 첫 동작 (탭, 스와이프 등) 이 항상 무시되는 문제
* `수정` 플로팅 버튼의 "스크립트 실행" 대화상자에서 백그라운드로 파일 작업을 하면 앱이 크래시할 수 있는 문제
* `수정` 홈 Activity 수명 주기가 끝난 뒤 홈에 다시 들어오면 플로팅 버튼 상태가 초기화될 수 있는 문제
* `수정` 업데이트 확인에서 다운로드를 중단한 뒤에도 네트워크 패킷 획득이 백그라운드에서 계속되는 문제 (시험 수정)
* `수정` 빌드 도구에서 isCleanup[Paddle/Rapid]Ocr 옵션을 활성화했을 때 Rebuild Project 작업이 정상 완료되지 않는 문제
* `개선` Paddle OCR (PP-OCRv3) 관련 기능의 플러그인화 _[`issue #334`](http://issues.autojs6.com/334)_ _[`issue #331`](http://issues.autojs6.com/331)_ _[`issue #325`](http://issues.autojs6.com/325)_
* `개선` runtime.loadJar 메서드의 호환성 향상 (by [LYS86](https://github.com/LYS86)) _[`pr #475`](http://pr.autojs6.com/475)_
* `개선` ui.getStatusBarHeight 메서드/statusBarHeight 속성 (getter) 의 호환성을 일정 수준 향상
* `개선` console.log 등의 메서드가 전역 객체 (images, app, ocr 등) 출력 시 상세 정보 표시를 지원
* `개선` 콘솔에서 거대한 데이터를 출력할 때 상한에 따라 일부를 생략하여 출력 시간 단축
* `개선` 부동 콘솔 카운트다운 시작값을 6초에서 9초로 증가
* `개선` 부동 콘솔 내부를 잠금 없는 구조와 큐 처리로 변경하여 설정 효율 및 성공률 향상
* `개선` 부동 콘솔 배경색 API (투명도/착색/기본색)를 Android 디자인 규칙에 맞게 개선 _[`issue #458`](http://issues.autojs6.com/458)_
* `개선` dialogs.build 메서드가 MaterialDialog.Builder 의 네이티브 옵션 인자를 지원
* `개선` dialogs.build 메서드의 animation/linkify 옵션 인자가 느슨한 문자열 매칭을 지원
* `개선` device.rotation/orientation/width/height 속성의 화면 방향과 너비/높이 조회 안정성 및 일관성 개선
* `개선` app.launchDual/startDualActivity 등의 메서드의 실행 효율 향상 및 호환성 강화
* `개선` android.graphics.Paint#setColor 가 ColorInt/ColorHex/ColorName 등의 색상 인자를 정상적으로 파싱 가능
* `개선` 내장 모듈 관련 메서드의 실인자 타입 예외 메시지에 타입 요약 정보를 추가
* `개선` 내장 모듈 (dayjs/cheerio/i18n)을 스크립트 실행 방식에서 전역 지연 로드로 전환
* `개선` 파일 관리자에서 플로팅 버튼 확장 후 메뉴 항목 클릭 시 메뉴 접힘 타이밍을 최적화
* `개선` 파일 관리자/작업 패널이 파일/작업 개수 통계 정보 표시를 지원
* `개선` 코드 편집기에서 파일 저장 실패 시 자동으로 초안 저장하고 새 파일로 다른 이름 저장을 지원
* `개선` 코드 편집기에서 대용량 파일 로딩 시 일정 수준의 부드러움을 향상
* `개선` 코드 편집기의 "찾기/바꾸기" 가 상태 유지 및 검색 개수 실시간 표시를 지원
* `개선` 코드 편집기에서 저장을 요청할 때 편집기 종료 전에 저장 성공을 보장하여 저장 실패율을 낮춤
* `개선` 코드 편집기의 저장 버튼 상태가 사용자 주관 논리에 더 부합하도록 개선
* `개선` 코드 편집기가 "-", "=", "(", "[", "{", "<" 등의 키 길게 누르기 기능을 지원
* `개선` 앱 패키징 처리 대화상자에 "중단" 버튼 추가
* `개선` 앱 패키징 처리 대화상자의 표시 방식을 개선하고 소요 시간 통계를 추가
* `개선` 새 설정으로 패키징 앱을 설치할 때 기존 앱의 관련 설정을 덮어쓰도록 개선
* `개선` 앱 패키징 설정 페이지에서 필요한 권한 (WAKE_LOCK/INTERNET/WRITE_EXTERNAL_STORAGE/...) 을 기본 선택 _[`issue #397`](http://issues.autojs6.com/397)_
* `개선` 앱 패키징 설정 페이지에서 더 많은 옵션의 읽기 및 설정을 지원 (시작 시 로그 표시/시작 시 스플래시 표시/스플래시 슬로건 텍스트/...)
* `개선` 앱 패키징 설정 페이지에 포그라운드 서비스 스위치 추가 _[`issue #406`](http://issues.autojs6.com/406)_
* `개선` 스크립트 프로젝트 설정 파일 저장 시 키 이름 충돌 감지 메커니즘을 추가하여 키 이름의 모호성을 방지
* `개선` 크래시 보고 페이지가 두 손가락 확대/축소를 통한 글꼴 크기 조정 및 자주 쓰는 기능 버튼 추가를 지원
* `개선` 앱 런처 아이콘이 적응형 아이콘 기능을 지원 _[`issue #405`](http://issues.autojs6.com/405)_
* `개선` Rhino 엔진이 제네릭 시그니처 파싱에 실패할 때 원시 reflection 타입으로 폴백하여 낮은 Android 버전에서 reflection 메서드 사용성을 강화
* `개선` 홈 서랍의 스위치형 항목에 구분선을 추가하고, 제목 텍스트 영역 클릭 시 상세 대화상자를 표시하며, 필요에 따라 시스템 설정으로 빠른 이동을 지원
* `개선` AutoJs6 시작 또는 재시작 시 홈 서랍의 "클라이언트 모드" 제목 텍스트 영역을 눌러 연결 시도를 중단할 수 있음
* `개선` 클라이언트 모드 연결이 IPv6 주소 및 도메인 주소 연결을 지원
* `개선` 클라이언트 모드 연결이 특수 목적 IPv4 주소 (loopback/broadcast/multicast/reserved/...) 에 대한 감지 안내를 지원
* `개선` 클라이언트 모드 연결이 연결 상태 표시 및 관리 (주소 수정/연결 중단) 를 지원
* `개선` 서버 모드 연결이 연결된 클라이언트 수 표시를 지원
* `개선` 알림 권한 읽기가 자동 재연결 메커니즘 ([requestRebind](https://developer.android.com/reference/android/service/notification/NotificationListenerService#requestRebind(android.content.ComponentName))) 을 지원하여 알림 감시 관련 기능의 안정성을 향상
* `개선` 플로팅 버튼이 백그라운드에서 Activity 를 시작할 때의 안전성을 강화하여 앱 크래시를 방지
* `개선` 플로팅 버튼의 "더보기" 대화상자가 비동기 데이터 로딩 방식을 사용하여 표시의 부드러움을 향상
* `개선` 플로팅 버튼의 "스크립트 실행" 대화상자에 "홈" 메뉴 항목 추가
* `개선` 플로팅 버튼의 "스크립트 실행" 대화상자가 최소화 및 상태 복원을 지원하고, 가능한 한 창 상주 또는 자동 복원을 유지
* `개선` Shizuku 권한을 사용한 스크립트 녹화 및 녹화 재생을 지원 (재생의 부드러움은 일부 영향을 받을 수 있음) _[`issue #320`](http://issues.autojs6.com/320)_
* `개선` 테마 색상 설정 페이지에서 테마 색상 위치 지정에 빠른 위치 찾기 방식을 사용하여 효율 향상
* `개선` 폐기된 [LocalBroadcastManager](https://developer.android.com/jetpack/androidx/releases/localbroadcastmanager) 를 [LiveData](https://developer.android.com/topic/libraries/architecture/livedata) 및 [SharedFlow](https://developer.android.com/kotlin/flow/stateflow-and-sharedflow) 로 대체
* `개선` Gradle 빌드 스크립트에서 7z 형식 파일의 해제 효율 향상
* `개선` Gradle 빌드 스크립트가 상세한 Android Studio IDE 버전 (예: "2025.1.4.7") 획득을 지원
* `개선` Gradle 빌드 스크립트가 VersionCodesList 클래스에 필요한 데이터 자동 생성에 대응하여 스크립트 시작 지연을 줄임
* `개선` [Version Catalogs](https://developer.android.com/build/migrate-to-catalogs) 를 사용하여 Gradle 의존성과 플러그인 버전을 중앙 관리
* `개선` Gradle 빌드 스크립트를 모듈화하고, 공유 빌드 로직을 build-logic 으로 이동해 convention plugin 으로 추상화
* `개선` Gradle convention plugin 을 사용하여 로컬 AAR 라이브러리 로딩 로직을 단순화
* `개선` Gradle 9 적응을 위해 "android.enableJetifier=true" Gradle 설정 옵션 제거
* `개선` 빌드 환경 차이를 줄이기 위해 sourceCompatibility/targetCompatibility 대신 [Toolchain](https://docs.gradle.org/current/userguide/toolchains.html) 사용
* `의존성` 모듈화 Expandable Layout 버전 1.6.0
* `의존성` 모듈화 Expandable RecyclerView 버전 3.0.0-RC1
* `의존성` RecyclerView Flexible Divider 버전 1.4.0 모듈화
* `의존성` 현지화된 Root Shell 버전 1.6
* `의존성` AndroidX Activity (KTX) 버전 1.12.2 추가
* `의존성` AndroidX Core (KTX) 버전 1.15.0 추가
* `의존성` AndroidX Work Runtime 버전 2.11.0 추가
* `의존성` AndroidX Interpolator 버전 1.0.0 추가
* `의존성` Room RxJava2 버전 2.8.1 추가
* `의존성` Android SDK 버전 35 -> 36 으로 업그레이드
* `의존성` Gradle 8 버전 8.14 -> 8.14.4 로 업그레이드
* `의존성` Gradle 9 버전 8.14 -> 9.4.0 로 업그레이드
* `의존성` Rhino 버전 1.8.1-SNAPSHOT -> 2.0.0-SNAPSHOT 로 업그레이드
* `의존성` Desugar JDK Libs 버전 2.0.4 -> 2.1.5 로 업그레이드
* `의존성` Android Material 버전 1.12.0 -> 1.13.0 로 업그레이드
* `의존성` AndroidX AppCompat 버전 1.7.0 -> 1.7.1 로 업그레이드
* `의존성` AndroidX Room 버전 2.7.1 -> 2.7.2 로 업그레이드
* `의존성` AndroidX WebKit 버전 1.13.0 -> 1.14.0 로 업그레이드
* `의존성` Material Progressbar 버전 1.4.2 -> 1.6.1 로 업그레이드
* `의존성` Apache Commons Lang3 버전 3.16.0 -> 3.18.0 업그레이드
* `의존성` Retrofit2 Retrofit 버전 2.11.0 -> 2.12.0 로 업그레이드
* `의존성` Retrofit2 Converter Gson 버전 2.11.0 -> 2.12.0 로 업그레이드
* `의존성` Retrofit2 RxJava2 버전 2.11.0 -> 2.12.0 로 업그레이드
* `의존성` Joda Time 버전 2.12.7 -> 2.14.0 로 업그레이드
* `의존성` Gson 버전 2.11.0 -> 2.13.1 로 업그레이드
* `의존성` ARSCLib 버전 1.3.1 -> 1.3.5 로 업그레이드
* `의존성` Jsoup 버전 1.19.1 -> 1.20.1 로 업그레이드
* `의존성` JUnit Jupiter 버전 5.10.3 -> 5.13.0 업그레이드
* `의존성` OpenCC 버전 1.2.0 -> 1.2.2 로 업그레이드
* `의존성` Android Support Annotation v7 버전 28.0.0 제거
* `의존성` Android Support AppCompat v7 버전 28.0.0 제거
* `의존성` Android Support RecyclerView v7 버전 28.0.0 제거

# v6.6.4

###### 2025/05/31

* `힌트` API 변경: ui.(status/navigation)BarAppearanceLight[By] -> ui.(status/navigation)BarIconLight[By]
* `추가` util.dpToPx/spToPx/pxToDp/pxToSp 메서드(픽셀 단위 변환용)
* `수정` 화면을 가로 모드로 회전하면 자막이 완전히 표시되지 않을 수 있는 문제
* `수정` 화면을 가로 모드로 회전하면 일부 페이지 콘텐츠가 사이드 내비게이션 바에 가려지는 문제
* `수정` Android 15 일부 페이지에서 상태 표시줄 배경 색칠 영역이 불완전한 문제 _[`issue #398`](http://issues.autojs6.com/398)_
* `수정` 코드 편집기가 신뢰도 낮은 인코딩으로 파일을 기록해 디코딩 오류가 발생할 수 있는 문제(수정 시도)
* `개선` 앱 및 개발자 정보 페이지의 레이아웃 적응성 향상 및 불필요한 레이아웃 분류 제거
* `개선` README.md 빌드 절에 설정 페이지로 이동하는 방법 추가 _[`issue #404`](http://issues.autojs6.com/404)_
* `의존성` AndroidX ConstraintLayout 버전 2.2.1 추가

# v6.6.3

###### 2025/05/27

* `추가` 출시 기록 기능, 다국어 출시 기록 및 통계 보기
* `추가` timers.keepAlive 메서드 (전역으로 승격) 로 스크립트 활성 유지
* `추가` engines.on('start/stop/error', callback) 등의 이벤트 리스너로 엔진 전역 이벤트 수신
* `추가` images.detectMultiColors 메서드로 여러 지점 색상 검사 _[`issue #374`](http://issues.autojs6.com/374)_
* `추가` images.matchFeatures/detectAndComputeFeatures: 풀 해상도 이미지 검색 (참조 [Auto.js Pro](https://g.pro.autojs.org/)) _[`issue #366`](http://issues.autojs6.com/366)_
* `추가` images.compressToBytes 메서드로 이미지를 압축하여 바이트 배열 반환
* `추가` images.downsample 메서드, 이미지 다운샘플링 후 새 ImageWrapper 객체 반환
* `추가` ui.keepScreenOn 메서드로 UI 페이지가 포커스될 때 화면 켜짐 유지
* `추가` ui.root 프로퍼티 (getter) 로 UI 레이아웃 내 '윈도우 콘텐츠 루트 컨테이너' 노드를 가져옴
* `추가` webview 요소의 JsBridge 기반 Web 레이아웃 지원 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (참조: 예제 코드 > 레이아웃 > 대화형 HTML/Vue2 + Vant (SFC)) _[`issue #281`](http://issues.autojs6.com/281)_
* `추가` 레이아웃 인스펙터가 요소 숨기기 지원 (기여 [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #371`](http://pr.autojs6.com/371)_ _[`issue #355`](http://issues.autojs6.com/355)_
* `수정` Docs 탭 및 Docs 액티비티의 온라인 문서가 시스템 네비게이션 바에 가려질 수 있는 문제 수정
* `수정` 일부 페이지에서 Toolbar 버튼을 누르면 제목 클릭 이벤트가 잘못 발생하는 문제 수정
* `수정` 일부 기기에서 코드 편집기 빈 줄이 □로 표시되던 문제 (임시 수정)
* `수정` 테마 색상 설정의 컬러 피커 대화상자가 무한 중첩되는 문제 수정
* `수정` Android 15 일부 페이지에서 상태 표시줄 배경색이 테마 색상과 동기화되지 않는 문제 수정
* `수정` 접근성 서비스가 꺼진 상태에서 볼륨 업 키가 모든 스크립트를 중지하지 않는 문제 수정
* `수정` 예약 작업에서 사용자 정의 브로드캐스트 메시지를 편집할 때 IME가 입력 영역을 덮는 문제 수정
* `수정` webview 내부 컨트롤이 소프트 키보드를 정상적으로 호출하지 못하는 문제 수정
* `수정` APK 정보 대화상자가 앱 이름이나 SDK 정보를 가져오지 못하는 문제 수정
* `수정` 파일 관리자 예제에서 프로젝트 폴더 진입 시 하위 폴더 내용이 로드되지 않는 문제 수정
* `수정` Android 15 UI 모드에서 상태 표시줄이 상단 콘텐츠를 가리는 문제 수정
* `수정` dialogs 모듈이 customView 프로퍼티를 지원하지 않는 문제 수정 _[`issue #364`](http://issues.autojs6.com/364)_
* `수정` dialogs.input 의 expression 매개변수가 실행 결과를 반환하지 않는 문제 수정
* `수정` JavaAdapter 사용 시 ClassLoader 스택 오버플로우가 발생하는 문제 수정 _[`issue #376`](http://issues.autojs6.com/376)_
* `수정` console.setContentTextColor 가 기본 텍스트 색상을 리셋하는 문제 수정 _[`issue #346`](http://issues.autojs6.com/346)_
* `수정` console.setContentBackgroundColor 가 색상 이름을 허용하지 않는 문제 수정 _[`issue #384`](http://issues.autojs6.com/384)_
* `수정` images.compress 구현 수정: 다운샘플링 대신 인코딩 품질을 변경
* `수정` images.resize 메서드가 올바르게 동작하지 않는 문제 수정
* `수정` engines.all 이 ConcurrentModificationException 을 발생시킬 수 있는 문제 수정 _[`issue #394`](http://issues.autojs6.com/394)_
* `수정` README.md 일부 언어의 날짜 형식 오류 수정
* `수정` Gradle 빌드가 라이브러리 아카이브 크기 오류로 실패할 수 있는 문제 수정 _[`issue #389`](http://issues.autojs6.com/389)_
* `개선` 레이아웃 인스펙터 메뉴에 기능 그룹화를 위한 그라데이션 구분선 추가
* `개선` project.json 이 스크립트 프로젝트 permissions 옵션 지원 (기여 [wirsnow](https://github.com/wirsnow)) _[`pr #391`](http://pr.autojs6.com/391)_ _[`issue #362`](http://issues.autojs6.com/362)_
* `개선` 단일 파일 패키징 시 설치된 앱의 선언 권한을 자동 읽어 표시 _[`issue #362`](http://issues.autojs6.com/362)_
* `개선` 테마 색상 적용 범위 확대, 더 많은 위젯 지원
* `개선` 메인 페이지 드로어 폭이 가로 및 초광폭 화면에 적응
* `개선` '앱 정보' 및 '개발자 정보' 페이지에 가로 및 컴팩트 레이아웃 추가
* `개선` 설정 대화상자에 '기본값 사용' 메뉴 추가
* `개선` 파일 관리자 FAB가 영역 밖을 터치하면 자동으로 숨김
* `개선` 비동기 로드로 파일 관리자 리스트 스크롤 부드러움 향상
* `개선` 코드 포매터가 `??`, `?.`, `??=` 연산자 지원
* `개선` 코드 편집기의 GB18030, UTF-16 (LE/BE), Shift_JIS 등 인코딩 파일 읽기/쓰기 지원
* `개선` 코드 편집기가 파일 상세 정보(경로/인코딩/줄바꿈 형식/총 바이트 및 문자 수 등) 표시를 지원 _[`issue #395`](http://issues.autojs6.com/395)_
* `개선` Intent 작업(편집/보기/설치/전송/재생 등)의 오류 메시지 추가
* `개선` webview 요소의 url 속성이 상대 경로 지원
* `개선` ImageWrapper#saveTo 의 path 매개변수가 상대 경로 지원
* `개선` images.save 가 PNG 압축을 quality 매개변수로 지원 _[`issue #367`](http://issues.autojs6.com/367)_
* `개선` 무시한 업데이트 목록 및 클라이언트 모드 주소 초기화 기능 추가
* `개선` 버전 업데이트 정보가 현재 UI 언어로 표시
* `개선` 콘솔 스크립트 예외 메시지 내용 및 형식 개선
* `개선` 샘플 코드 폴더를 초기 내용으로 재설정 기능
* `개선` APK 서명 검증 속도 향상
* `개선` APK/미디어 파일 정보 대화상자 속도 및 표시 로직 최적화
* `개선` Gradle 빌드 스크립트가 최신 버전에 더 유연하게 대응 _[`discussion #369`](http://discussions.autojs6.com/369)_
* `의존성` 내장 Material Dialogs 버전 0.9.6.0 (모듈화)
* `의존성` 내장 Material Date Time Picker 버전 4.2.3 (모듈화)
* `의존성` 내장 libimagequant 버전 2.17.0 (현지화)
* `의존성` 내장 libpng 버전 1.6.49 (현지화)
* `의존성` 추가 ICU4J 버전 77.1
* `의존성` 추가 Jsoup 버전 1.19.1
* `의존성` 추가 Material Progressbar 버전 1.4.2
* `의존성` 추가 Flexmark Java HTML to Markdown 버전 0.64.8
* `의존성` 업데이트 Gradle 8.14-rc-1 -> 8.14
* `의존성` 업데이트 AndroidX Room 2.7.0 -> 2.7.1

# v6.6.2

###### 2025/04/16

* `추가` ui.statusBarAppearanceLight/statusBarAppearanceLightBy/navigationBarColor 등 메서드, 상태 표시줄/탐색 표시줄 스타일 설정
* `추가` ui.statusBarHeight 속성 (getter) 을 사용하여 상태 표시줄의 높이를 가져옴 _[`issue #357`](http://issues.autojs6.com/357)_
* `추가` images.flip 메서드를 통해 이미지를 반전 _[`issue #349`](http://issues.autojs6.com/349)_
* `추가` 설정 페이지에 '파일 확장자' 옵션 추가
* `추가` 테마 색상 설정의 그룹, 위치 찾기, 검색, 기록 및 색상 선택기 강화 기능 지원
* `수정` Android 15 에서 상태 표시줄 배경색이 테마 색상과 일치하지 않는 문제를 수정
* `수정` plugins.load 메서드가 플러그인을 올바르게 로드하지 못하는 문제를 수정 _[`issue #290`](http://issues.autojs6.com/290)_
* `수정` Android 7.x 에서 dx 라이브러리가 올바르게 동작하지 않는 문제를 수정 _[`issue #293`](http://issues.autojs6.com/293)_
* `수정` require 를 사용해 내장 모듈을 가져올 때 ScriptRuntime 의 동기화 상태에 문제가 발생하는 (임시 해결) 문제를 수정 _[`issue #298`](http://issues.autojs6.com/298)_
* `수정` notice 모듈에 getBuilder 등의 확장 메서드가 없는 문제를 수정 _[`issue #301`](http://issues.autojs6.com/301)_
* `수정` shizuku/shell 메서드가 문자열 파라미터를 받지 않는 문제를 수정 _[`issue #310`](http://issues.autojs6.com/310)_
* `수정` colors.pixel 메서드가 단일 채널 이미지 파라미터를 받지 않는 문제를 수정 _[`issue #350`](http://issues.autojs6.com/350)_
* `수정` engines.execScript / execScriptFile 메서드가 스크립트 실행 시 기본 작업 디렉토리를 잘못 설정하는 문제를 수정 _[`issue #358`](http://issues.autojs6.com/358)_ _[`issue #340`](http://issues.autojs6.com/340)_ _[`issue #339`](http://issues.autojs6.com/339)_
* `수정` floaty.window / floaty.rawWindow 가 서브 스레드에서 실행되지 않는 문제를 수정
* `수정` floaty.getClip이 클립보드 내용을 정상 조회하지 못할 수 있는 문제 _[`issue #341`](http://issues.autojs6.com/341)_
* `수정` ui.inflate 의 반환 값에서 attr, on, click 등의 프로토타입 메서드가 누락되는 문제를 수정
* `수정` XML 구문을 사용하여 JavaScript 표현식을 속성 값으로 사용할 때, 스코프 컨텍스트가 올바르게 바인딩되지 않는 문제 _[`issue #319`](http://issues.autojs6.com/319)_
* `수정` 일부 메서드의 예외를 try/catch 블록으로 잡지 못하는 문제 _[`issue #345`](http://issues.autojs6.com/345)_
* `수정` 레이아웃 분석 페이지에서 코드 생성 중 앱이 종료되는 문제를 수정 _[`issue #288`](http://issues.autojs6.com/288)_
* `수정` 패키지화된 앱에서 shizuku 모듈을 제대로 사용할 수 없는 문제를 수정 _[`issue #227`](http://issues.autojs6.com/227)_ _[`issue #231`](http://issues.autojs6.com/231)_ _[`issue #284`](http://issues.autojs6.com/284)_ _[`issue #287`](http://issues.autojs6.com/287)_ _[`issue #304`](http://issues.autojs6.com/304)_
* `수정` 코드 에디터에서 줄 끝으로 이동할 때 커서가 다음 줄 맨 앞으로 이동하는 문제를 수정
* `수정` 설정 페이지의 다이얼로그 요소를 연속해서 빠르게 탭할 경우 앱이 종료되는 문제를 수정
* `개선` 패키지 앱 템플릿의 APK 파일 크기 최적화
* `개선` 앱 (및 패키지 앱) 이 더 많은 권한을 지원하도록 개선 _[`issue #338`](http://issues.autojs6.com/338)_
* `개선` 앱 패키징 설정 페이지에서 Pinyin 라이브러리 옵션을 지원합니다
* `개선` 패키지 앱 메인 페이지에서 상태 표시줄 배경과 텍스트 색상을 최적화
* `개선` 패키지 앱 설정 페이지에 전체 파일 접근 및 알림 전송과 같은 특수 권한용 스위치 추가 _[`issue #354`](http://issues.autojs6.com/354)_
* `개선` 컨트롤의 텍스트와 아이콘 색상이 테마의 밝기에 따라 자동으로 조정되도록 개선
* `개선` 컨트롤 색상과 배경 간의 대비가 낮을 때 시각적 경험 개선
* `개선` 컬러 피커의 HEX 입력란에서 클립보드에서 붙여넣기 시 호환성 개선
* `개선` 앱 내비게이션 바를 시각적 경험을 위해 투명 또는 반투명으로 설정
* `개선` 라이트 모드에서 상태 표시줄과 내비게이션 바의 기본 UI 모드가 `md_grey_50` 색상으로 설정되도록 개선
* `개선` 홈 드로어의 접근성 서비스 스위치가 스크립트 코드와 동기화되도록 개선
* `개선` 메인 페이지의 문서 페이지에 양방향 검색 버튼 추가
* `개선` 메인 페이지 '파일' 탭에서 길게 눌러 플로팅 버튼의 표시 상태를 전환할 수 있도록 개선
* `개선` 코드 에디터 타이틀이 폰트 크기를 자동으로 조절하도록 개선
* `개선` 로그 페이지의 플로팅 버튼 표시가 리스트 스크롤 동작과 연동되도록 개선
* `개선` 스크립트 프로젝트의 project.json 설정 파일이 더 많은 패키징 옵션을 지원하도록 개선 _[`issue #305`](http://issues.autojs6.com/305)_ _[`issue #306`](http://issues.autojs6.com/306)_
* `개선` project.json 설정 파일이 옵션 이름의 유연한 매칭과 별칭 호환을 지원하도록 개선
* `개선` APK 파일 정보 대화상자에 파일 크기와 서명 스킴 정보를 추가
* `개선` APK 파일 정보 대화상자가 텍스트 복사 및 앱 상세 정보로 이동하기 위한 클릭 리스너를 지원하도록 개선
* `개선` com.stardust 접두어를 가진 패키지를 복원하여 코드 호환성을 개선 _[`issue #290`](http://issues.autojs6.com/290)_
* `개선` floaty.window / floaty.rawWindow 메서드가 메인 스레드와 서브 스레드 모두에서 실행되도록 개선
* `개선` 글로벌 메서드 getClip 이 필요에 따라 floaty.getClip 을 사용하도록 하여 호환성을 개선
* `개선` files.path 및 관련 메서드가 null 경로일 경우에도 적절하게 처리되도록 개선
* `개선` 최신 공식 Rhino 엔진과의 동기화 및 코드 조정
* `개선` README.md 를 개선하여 프로젝트 빌드 및 실행 방법에 대한 문서를 보강 _[`issue #344`](http://issues.autojs6.com/344)_
* `의존성` Eclipse Paho Client Mqtt V3 버전 1.1.0 추가 _[`issue #330`](http://issues.autojs6.com/330)_
* `의존성` Android SDK 버전을 34 에서 35 로 업데이트
* `의존성` Gradle 을 8.12 에서 8.14-rc-1 로 업데이트
* `의존성` Rhino 를 1.8.0-SNAPSHOT 에서 1.8.1-SNAPSHOT 으로 업데이트
* `의존성` AndroidX RecyclerView 버전 1.3.2 -> 1.4.0 업그레이드
* `의존성` AndroidX Room 을 2.6.1 에서 2.7.0 으로 업데이트
* `의존성` AndroidX WebKit 을 1.12.1 에서 1.13.0 으로 업데이트
* `의존성` Pinyin4j 를 2.5.0 에서 2.5.1 로 업데이트

# v6.6.1

###### 2025/01/01

* `추가` 중국어 병음 변환을 위한 Pinyin 모듈 (프로젝트 문서 참고 > [중국어 병음](https://docs.autojs6.com/#/pinyin))
* `추가` 중국어 병음 변환을 위한 Pinyin4j 모듈 (프로젝트 문서 참고 > [중국어 병음](https://docs.autojs6.com/#/pinyin4j))
* `추가` UiObject#isSimilar 및 UiObjectCollection#isSimilar 메서드, 요소/컬렉션의 유사 여부 판단
* `추가` currentComponent 전역 메서드, 현재 Activity 구성요소 이름 조회
* `수정` 일부 환경에서 이전 버전으로 롤백하여 프로젝트가 정상적으로 컴파일되지 않는 문제
* `수정` 존재하지 않는 메서드를 호출할 때 발생할 수 있는 "비원시 값" 예외
* `수정` 일부 기기에서 스크립트 바로가기를 정상적으로 추가할 수 없는 문제 (임시 수정) _[`issue #221`](http://issues.autojs6.com/221)_
* `수정` automator.click/longClick 메서드의 파라미터 유형 제한 오류 _[`issue #275`](http://issues.autojs6.com/275)_
* `수정` 선택자가 ConsString 유형의 파라미터를 지원하지 않는 문제 _[`issue #277`](http://issues.autojs6.com/277)_
* `수정` UiObjectCollection 인스턴스에서 메서드 및 속성이 누락된 문제
* `개선` 앱 패키징 설정 페이지에서 서명 설정, keystore 관리, 권한 설정을 지원합니다 (by [luckyloogn](https://github.com/luckyloogn)) _[`pr #286`](http://pr.autojs6.com/286)_
* `개선` 단일 파일을 패키징할 때 자동 생성된 패키지 이름 접미사를 간체자로부터 병음으로 변환 (다음 음도 지원)
* `개선` 플로팅 윈도우의 현재 패키지 이름 및 현재 활동 이름의 인식 정확도가 향상되었습니다 (우선 순위: Shizuku > Root > A11Y)
* `개선` currentPackage 및 currentActivity 의 인식 정확도가 향상되었습니다 (우선 순위: Shizuku > Root > A11Y)
* `개선` 로그 창의 개별 항목 텍스트를 두 번 클릭/길게 눌러 선택하는 기능 복원 _[`issue #280`](http://issues.autojs6.com/280)_
* `개선` project.json 파일이 손상된 경우에도 가능한 한 중요한 정보를 복원
* `개선` UiSelector#findOnce 및 UiSelector#find 메서드에서 음수 인수 지원
* `개선` UI 요소 및 className 관련 선택자가 RecyclerView, Snackbar 등과 같은 더욱 다양한 패키지 이름 접두사 생략 형식을 지원
* `개선` app.startActivity/startDualActivity 메서드의 적응성이 향상되었습니다
* `개선` Rhino 엔진의 최신 업스트림 코드를 동기화하고 기존 프로젝트에 맞게 조정합니다
* `의존성` Pinyin4j 버전 2.5.0 추가
* `의존성` Jieba Analysis 버전 1.0.3-SNAPSHOT (수정된 버전) 추가
* `의존성` Gradle 버전을 8.11.1 에서 8.12 로 업그레이드

# v6.6.0

###### 2024/12/02 - 내장 모듈 재작성, 신중한 업그레이드 필요

* `힌트` 기존 모듈이 스크립트 실행 효율성을 높이기 위해 Kotlin 으로 재작성되었으나, 개선을 위한 몇 가지 반복이 필요합니다
* `힌트` 내장된 init.js 파일은 기본적으로 비어 있지만, 개발자가 사용자 정의를 위해 모듈을 마운트할 수 있습니다
* `추가` axios/cheerio 모듈, 네트워크 요청과 HTML 분석에 사용 (Ref to [AutoX](https://github.com/kkevsekk1/AutoX))
* `추가` sqlite 모듈, SQLite 데이터베이스 작업에 사용 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (참조: 프로젝트 문서 > [SQLite](https://docs.autojs6.com/#/sqlite))
* `추가` mime 모듈, MIME 유형 문자열을 처리하고 구문 분석하는 데 사용됩니다 (프로젝트 문서 > [MIME](https://docs.autojs6.com/#/mime) 참조)
* `추가` nanoid 모듈, 문자열 ID 생성 (Ref to [ai/nanoid](https://github.com/ai/nanoid))
* `추가` sysprops 모듈, 런타임 환경의 구성 데이터를 얻는 데 사용됩니다 (프로젝트 문서 > [시스템 속성](https://docs.autojs6.com/#/sysprops) 참조)
* `추가` ocr 모듈은 [Rapid OCR](https://github.com/RapidAI/RapidOCR) 엔진을 지원합니다
* `추가` 레이아웃 분석은 창 전환을 지원합니다 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `추가` auto.clearCache 메서드, 요소 캐시 삭제 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `추가` threads.pool 메서드, 스레드 풀 생성 및 사용 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `추가` images.matchTemplate의 useTransparentMask 옵션, 투명 이미지 검색에 사용 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `추가` images.requestScreenCaptureAsync 메서드, UI 모드에서 비동기로 화면 캡처 권한 요청 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `추가` images.requestScreenCapture의 isAsync 옵션, 비동기 화면 캡처에 사용 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `추가` images.on('screen_capture', callback) 등 이벤트 감시 메서드, 화면 캡처 사용 가능 이벤트 감시 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `추가` images.stopScreenCapture 메서드, 화면 캡처 요청 관련 리소스를 명시적으로 해제 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `추가` images.psnr/mse/ssim/mssim/hist/ncc 및 images.getSimilarity 메소드는 이미지 유사성 측정값을 얻는 데 사용됩니다
* `추가` images.isGrayscale 메소드는 이미지가 그레이스케일인지 여부를 결정하는 데 사용됩니다
* `추가` images.invert 메서드, 이미지 색상 반전
* `추가` s13n.point/time 메소드는 포인트 객체와 시간 객체를 정규화하는 데 사용됩니다 (프로젝트 문서 > [정규화](https://docs.autojs6.com/#/s13n) 참조)
* `추가` console 모듈의 gravity (중력), touchThrough (터치 통과), backgroundTint (배경 착색) 등 메서드 (참조: 프로젝트 문서 > [콘솔](https://docs.autojs6.com/#/console))
* `추가` Mathx.randomInt/randomFloat 메서드, 지정 범위의 무작위 정수/부동소수점 수 조회
* `추가` app.launchDual/startDualActivity 등의 메소드는 듀얼 실행 애플리케이션 처리를 위해 사용됩니다 (Shizuku 또는 Root 권한이 필요) (실험적)
* `추가` app.kill 메소드는 애플리케이션을 강제로 종료하는 데 사용됩니다 (Shizuku 또는 Root 권한이 필요)
* `추가` floaty.getClip 메서드, 부동 창 포커스를 이용하여 클립보드 내용 조회
* `수정` Fragment 하위 클래스 (예: [DrawerFragment](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/ui/main/drawer/DrawerFragment.kt#L369) / [ExplorerFragment](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/ui/main/scripts/ExplorerFragment.kt#L48) 등) 내의 View Binding 메모리 누수
* `수정` [ScreenCapture](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/core/image/capture/ScreenCapturer.java#L70) / [ThemeColorPreference](https://github.com/SuperMonster003/AutoJs6/blob/10960ddbee71f75ef80907ad5b6ab42f3e1bf31e/app/src/main/java/org/autojs/autojs/ui/settings/ThemeColorPreference.kt#L21) 등의 클래스 내의 인스턴스 메모리 누수
* `수정` Android 14 에서 스크린 캡처 권한을 요청할 때 앱이 충돌하는 문제 (by [chenguangming](https://github.com/chenguangming)) _[`pr #242`](http://pr.autojs6.com/242)_
* `수정` Android 14 에서 포어그라운드 서비스를 시작할 때 앱이 충돌하는 문제
* `수정` Android 14 에서 코드 에디터에서 실행 버튼을 클릭해도 점등되지 않는 문제
* `수정` 코드 편집기의 디버그 기능에서 FAILED ASSERTION 예외 발생
* `수정` 코드 편집기에서 디버그 중 편집기를 닫은 후 다시 정상적으로 디버그할 수 없는 문제
* `수정` 코드 편집기에서 행의 끝으로 이동할 때 끝 문자 누락 가능성 있는 문제
* `수정` 프로젝트 패키징 후 필요한 라이브러리 파일이 부족하여 앱이 정상적으로 실행되지 않을 수 있는 문제 _[`issue #202`](http://issues.autojs6.com/202)_ _[`issue #223`](http://issues.autojs6.com/223)_ _[`pr #264`](http://pr.autojs6.com/264)_
* `수정` 앱 패키지가 opencc 모듈을 정상적으로 사용할 수 없는 문제
* `수정` 프로젝트 편집 시 지정된 아이콘 리소스가 없는 경우 앱이 충돌하는 문제 _[`issue #203`](http://issues.autojs6.com/203)_
* `수정` 스크린 캡처 권한 획득 시 지정된 화면 방향의 스크린샷 리소스를 매개변수로 얻지 못할 수 있는 문제
* `수정` 일부 기기에서 스크립트 바로가기를 정상적으로 추가할 수 없는 문제 (시도 수정) _[`issue #221`](http://issues.autojs6.com/221)_
* `수정` http 모듈 및 관련 메소드를 호출할 때 축적된 요청으로 인해 전송 지연이 발생하는 문제 _[`issue #192`](http://issues.autojs6.com/192)_
* `수정` AutoJs6 가 메인 액티비티 페이지에 들어가기 전에 Shizuku 서비스가 정상적으로 사용할 수 없는 문제 (시도 수정) _[`issue #255`](http://issues.autojs6.com/255)_
* `수정` random(min, max) 메소드에서 결과가 오버플로우할 가능성이 있는 문제
* `수정` pickup 메소드의 결과형 매개변수가 빈 배열을 올바르게 전달할 수 없는 문제
* `수정` UiObject#bounds() 에서 얻은 컨트롤 경계가 의도와 다르게 변경될 수 있는 문제
* `수정` 서비스 이상 문제를 일으킬 수 있는 접근성 서비스의 자동 시작 (시도 수정)
* `수정` text/button/input 요소의 텍스트 내용에 하프 사이즈의 이중 따옴표가 포함된 경우 올바르게 구문 분석되지 않는 문제
* `수정` text/textswitcher 요소의 autoLink 속성이 작동하지 않는 문제
* `수정` 다른 스크립트가 동일한 ScriptRuntime 객체를 잘못 공유할 가능성이 있는 문제
* `수정` 전역 변수 HEIGHT/WIDTH가 getter 동적 속성을 잃는 문제
* `수정` 스크립트 시작 시 RootShell 이 즉시 로드되어 시작이 느려지는 문제
* `수정` 부동 콘솔 배경색 설정으로 둥근 모서리 스타일이 사라지는 문제
* `수정` 메인 화면에서 로그 페이지를 열 때 깜박일 수 있는 문제
* `수정` 홈페이지의 문서 페이지에서 왼쪽 또는 오른쪽으로 이동할 때 WebView 컨트롤이 ViewPager 전환을 유발할 수 있는 문제
* `수정` 파일 확장명이 대문자를 포함하는 경우 파일 관리자에서 인식하지 않는 문제
* `수정` 파일 관리자가 프로젝트 디렉토리에 처음 들어갔을 때 프로젝트를 자동으로 인식하지 못할 수 있는 문제
* `수정` 파일 관리자에서 폴더를 삭제 후 페이지가 자동 갱신되지 않는 문제
* `수정` 파일 관리자에서 파일 및 폴더를 정렬할 때 ASCII 의 선행 문자명을 멀리 두는 문제
* `개선` 앱 패키징 설정 페이지의 "사용 불가 ABI" 컨트롤에 대한 탭 안내 경험을 개선했습니다
* `개선` 단일 파일 패키징 시 적절히 정규화된 패키지명 자동 입력 및 잘못된 문자 필터 안내 지원
* `개선` 단일 파일 패키징 시 동일한 패키지 이름의 앱이 설치된 경우 아이콘을 자동 설정하고, 버전 번호와 버전명을 증가시키는 것을 지원
* `개선` 패키지 프로젝트 설정 파일이 abis/libs 옵션을 지원하고, 기본적으로 포함되는 ABI 아키텍처와 확장 라이브러리를 지정
* `개선` 패키지 프로젝트 설정 파일의 abis/libs 옵션이 무효하거나 사용할 수 없을 때 관련 메시지를 지원
* `개선` Shizuku 를 사용하여 '포인터 위치' 디스플레이 스위치를 제어하는 것을 지원
* `개선` Shizuku 를 사용하여 '미디어 프로젝션' 및 '보안 설정 수정' 권한 스위치를 제어하는 것을 지원
* `개선` automator.gestureAsync/gesturesAsync 가 콜백 함수 매개변수를 지원
* `개선` tasks 모듈이 동기화 방식으로 데이터베이스 작업을 수행하는 것을 지원, 데이터 액세스의 불일치 문제 방지
* `개선` 스크립트 실행 모드가 파이프 기호로 구분된 모드 매개변수 (예: `"ui|auto";`처럼 시작) 를 지원
* `개선` 스크립트 실행 모드가 싱글 쿼테이션 및 백틱을 지원하여 세미콜론 생략 (예: `'ui';` 또는 `'ui'`처럼 시작) 가능
* `개선` 스크립트 실행 모드가 axios, cheerio, dayjs 등의 모드 매개변수로 내장 확장 모듈의 빠른 가져오기를 지원 (예: `"axios";`처럼 시작)
* `개선` 스크립트 실행 모드가 x 또는 jsox 모드 매개변수로 JavaScript 내장 객체 확장 모듈의 빠른 활성화를 지원 (예: `"x";`처럼 시작)
* `개선` img의 src/path 속성이 로컬 상대 경로 지원 (예: `<img src="a.png" />`)
* `개선` 코드 편집기에서 Java 클래스나 패키지명을 가져오는 위치의 지능형 판단을 지원
* `개선` images 모듈이 이미지 매개변수로 경로의 직접 사용을 지원
* `개선` importPackage 가 문자열 매개변수를 지원
* `개선` 클라이언트 모드 IP 주소의 클립보드 가져오기 자동 인식 및 공백 키 자동 변환 지원
* `개선` 파일 관리자가 새 파일을 생성할 때 기본 접두사 선택 및 적절한 숫자 접미사의 자동 생성을 지원
* `개선` 파일 관리 프로젝트 실행 시 예외 메시지 구체화 _[`issue #268`](http://issues.autojs6.com/268)_
* `개선` 파일 관리자가 더 많은 유형을 지원하고, 해당 아이콘 심볼을 표시 (800 이상의 파일 타입 지원)
* `개선` 파일 관리자에서 편집 가능한 파일 타입 (jpg/doc/pdf/...) 에 편집 버튼 추가
* `개선` 파일 관리자가 APK 파일의 기본 정보, Manifest 정보 및 권한 목록을 표시하는 것을 지원
* `개선` 파일 관리자가 오디오 및 비디오 같은 미디어 파일의 기본 정보 및 MediaInfo 정보를 표시하는 것을 지원
* `개선` 정식 출시에서 LeakCanary를 제외하여 설치 패키지 크기 축소
* `개선` 프로젝트 소스 코드 내 모든 영어 주석에 한국어 번역 추가하여 읽기 쉬운 주석 개선
* `개선` README 및 CHANGELOG 에 여러 언어 지원 (스크립트를 통한 자동 생성)
* `개선` Gradle 빌드 스크립트의 버전 적응 능력을 개선
* `의존성` MIME Util 버전 2.3.1 추가
* `의존성` Toaster 버전 12.6 추가
* `의존성` EasyWindow (for Toaster) 버전 10.3 추가
* `의존성` Gradle 버전 8.5 -> 8.11.1 업그레이드
* `의존성` Rhino 버전 1.7.15-SNAPSHOT 에서 1.8.0-SNAPSHOT 으로 업그레이드
* `의존성` Android Material 버전 1.10.0 에서 1.12.0 으로 업그레이드
* `의존성` AndroidX Annotation 버전 1.7.0 에서 1.9.1 으로 업그레이드
* `의존성` AndroidX AppCompat 버전 1.6.1 에서 1.7.0 으로 업그레이드
* `의존성` AndroidX WebKit 버전 1.8.0 에서 1.12.1 으로 업그레이드
* `의존성` Apache Commons Lang3 버전 3.13.0 -> 3.16.0 업그레이드
* `의존성` ARSCLib 버전 1.2.4 에서 1.3.1 으로 업그레이드
* `의존성` Gson 버전 2.10.1 에서 2.11.0 으로 업그레이드
* `의존성` Jackson DataBind 버전 2.13.3 에서 2.13.4.2 로 업그레이드
* `의존성` Joda Time 버전 2.12.5 에서 2.12.7 로 업그레이드
* `의존성` LeakCanary 버전 2.12 에서 2.14 로 업그레이드
* `의존성` MLKit Barcode Scanning 버전 17.2.0 에서 17.3.0 으로 업그레이드
* `의존성` MLKit Text Recognition Chinese 버전 16.0.0 에서 16.0.1 로 업그레이드
* `의존성` Retrofit2 Converter Gson 버전 2.9.0 에서 2.11.0 으로 업그레이드
* `의존성` Retrofit2 Retrofit 버전 2.9.0 에서 2.11.0 으로 업그레이드
* `의존성` Desugar JDK Libs 버전 2.0.3 에서 2.0.4 로 업그레이드
* `의존성` Test Runner 버전 1.5.2 에서 1.6.2 로 업그레이드
* `의존성` JUnit Jupiter 버전 5.10.0 -> 5.10.3 업그레이드
* `의존성` OkHttp3 버전 5.0.0-alpha.11 에서 4.12.0 으로 다운그레이드

# v6.5.0

###### 2023/12/02

* `추가` opencc 모듈, 중국어 간체/번체 및 지역별 어휘 변환 (참조: 프로젝트 문서 > [중국어 변환](https://docs.autojs6.com/#/opencc)) (Ref to [LZX284](https://github.com/SuperMonster003/AutoJs6/pull/187/files#diff-8cff73265af19c059547b76aca8882cbaa3209291406f52df1dafbbc78e80c46R268))
* `추가` UiSelector 에 [plus](https://docs.autojs6.com/#/uiObjectType?id=m-plus) 및 [append](https://docs.autojs6.com/#/uiObjectType?id=m-append) 메소드 추가 _[`issue #115`](http://issues.autojs6.com/115)_
* `추가` 앱 패키징 설정 페이지에서 ABI 및 라이브러리 필터링을 지원합니다 (Ref to [AutoX](https://github.com/kkevsekk1/AutoX)) _[`issue #189`](http://issues.autojs6.com/189)_
* `수정` 번들 앱 파일 크기 비정상적으로 큰 문제 (참조 [AutoX](https://github.com/kkevsekk1/AutoX) / [LZX284](https://github.com/SuperMonster003/AutoJs6/pull/187/files#diff-d932ac49867d4610f8eeb21b59306e8e923d016cbca192b254caebd829198856R61)) _[`issue #176`](http://issues.autojs6.com/176)_
* `수정` 번들 앱이 일부 예외 메시지를 표시하지 못하고 인쇄하지 않는 문제
* `수정` 앱 패키징 설정 페이지에서 앱 아이콘 선택 후 빈 아이콘이 표시될 수 있던 문제를 수정했습니다
* `수정` ML Kit OCR 라이브러리를 포함한 패키징 앱에서 컨텍스트 미초기화 예외가 발생할 수 있는 문제
* `수정` ocr.recognizeText/detect 메소드가 작동하지 않는 문제
* `수정` 일부 텍스트 (로그 페이지 등) 의 언어가 앱 설정 언어와 일치하지 않는 문제
* `수정` 홈페이지 드로워 스위치 항목에서 일부 언어가 글자 넘침 현상이 발생할 수 있는 문제
* `수정` 일부 장치에서 접근성 서비스가 켜진 후 즉시 자동으로 꺼지고 아무 메시지도 표시되지 않는 문제 _[`issue #181`](http://issues.autojs6.com/181)_
* `수정` 일부 장치에서 접근성 서비스가 켜진 후 물리 버튼이 앱 충돌을 유발하는 문제 (시도됨) _[`issue #183`](http://issues.autojs6.com/183)_ _[`issue #186`](http://issues.autojs6.com/186#issuecomment-1817307790)_
* `수정` auto(true) 로 접근성 서비스를 다시 시작한 후 발생하는 pickup 기능 오류 문제 (시도됨) _[`issue #184`](http://issues.autojs6.com/184)_
* `수정` Android 7.x 에서 접근성 서비스를 사용할 수 없는 문제
* `수정` floaty 모듈에서 떠있는 창을 만들 때 발생할 수 있는 앱 충돌 문제 (시도됨)
* `수정` app.startActivity 에서 약칭 매개변수를 사용할 수 없는 문제 _[`issue #182`](http://issues.autojs6.com/182)_ _[`issue #188`](http://issues.autojs6.com/188)_
* `수정` importClass 를 사용할 때 클래스 이름이 전역 변수와 충돌하면 코드가 예외를 발생시키는 문제 _[`issue #185`](http://issues.autojs6.com/185)_
* `수정` Android 14 에서 runtime.loadJar/loadDex 메소드가 정상적으로 작동하지 않는 문제 (시도됨)
* `수정` 안드로이드 시스템의 빠른 설정 패널에서 "레이아웃 범위 분석" 및 "레이아웃 계층 분석"을 사용할 수 없는 문제 _[`issue #193`](http://issues.autojs6.com/193)_
* `수정` 자동 업데이트 검사가 앱 [ANR](https://developer.android.com/topic/performance/vitals/anr) 을 유발할 수 있는 문제 (시도됨) _[`issue #186`](http://issues.autojs6.com/186)_
* `수정` 파일 관리자에서 샘플 코드 폴더 클릭 후 '위로' 버튼을 클릭 시 작업 디렉터리 페이지로 돌아가지 않는 문제 _[`issue #129`](http://issues.autojs6.com/129)_
* `수정` 코드 편집기의 바꾸기 기능 사용 시 바꾸기 버튼이 표시되지 않는 문제
* `수정` 코드 편집기에서 길게 눌러 삭제 시 앱 충돌 문제가 발생할 수 있는 문제 (시도됨)
* `수정` 코드 편집기에서 fx 버튼 클릭 시 모듈 함수 빠른 선택 패널이 표시되지 않는 문제
* `수정` 코드 편집기 모듈 함수 빠른 선택 패널에 표시되는 함수 이름이 넘칠 수 있는 문제
* `개선` 코드 편집기 모듈의 빠른 기능 패널이 야간 모드에 적응합니다
* `개선` 포장된 애플리케이션의 시작 페이지가 야간 모드에 적응하고 애플리케이션 아이콘의 레이아웃이 조정됩니다
* `개선` 앱 패키징 설정 페이지에서 소프트 키보드 ENTER 키로 커서 초점을 이동할 수 있도록 지원합니다
* `개선` 앱 패키징 설정 페이지에서 ABI 제목과 라이브러리 제목을 눌러 전체 선택 상태를 전환할 수 있도록 지원합니다
* `개선` 앱 패키징 설정 페이지에서 기본 ABI를 더 똑똑하게 선택하고, 선택할 수 없는 항목에 대한 안내 힌트를 추가했습니다
* `개선` 파일 관리자의 폴더 마우스 오른쪽 클릭 메뉴에 애플리케이션 포장 옵션이 추가됩니다
* `개선` 파일 관리자에서 파일/폴더 유형 및 특성에 따라 메뉴 표시 조정
* `개선` 접근성 서비스가 활성화되었지만 제대로 작동하지 않는 경우, AutoJs6 홈페이지의 드로어 스위치에 비정상적인 상태가 반영됩니다
* `개선` 콘솔 오류 메시지 출력에 상세 스택 정보 첨부
* `의존성` ARSCLib 버전 1.2.4 추가
* `의존성` Flexbox 버전 3.0.0 추가
* `의존성` Android OpenCC 버전 1.2.0 추가
* `의존성` Gradle 버전 8.5-rc-1 -> 8.5 업그레이드

# v6.4.2

###### 2023/11/15

* `추가` dialogs.build 메서드는 inputSingleLine 옵션 매개변수를 지원합니다
* `추가` console.setTouchable 메서드, 부동 콘솔의 터치 가능 여부 설정 _[`issue #122`](http://issues.autojs6.com/122)_
* `수정` ocr 일부 메서드가 영역 인수를 인식하지 못하는 문제 _[`issue #162`](http://issues.autojs6.com/162)_ _[`issue #175`](http://issues.autojs6.com/175)_
* `수정` Android 7.x 에서 새로운 버전을 발견했을 때 버전 세부 정보를 가져올 수 없는 문제
* `수정` Android 14 에서 스크린샷 권한을 요청할 때 애플리케이션이 충돌하는 문제
* `수정` 홈 화면 드로어에서 '플로팅 버튼' 스위치를 빠르게 전환할 때 애플리케이션이 충돌할 수 있는 문제
* `수정` 메뉴를 사용해 플로팅 버튼을 닫을 때 애플리케이션을 재시작하면 플로팅 버튼이 여전히 표시되는 문제
* `수정` Android 13+ 설정에서 AutoJs6 언어를 전환해도 적용되지 않는 문제
* `수정` 빌드 도구가 처음 빌드할 때 OpenCV 리소스를 자동으로 배포하지 못하는 문제
* `개선` 네이티브 bridges 모듈로 스크립트 실행 효율성 향상 (Ref to [aiselp](https://github.com/aiselp/AutoX/commit/7c41af6d2b9b36d00440a9c8b7e971d025f98327))
* `개선` 접근성 서비스 관련 코드를 리팩토링하여 접근성 서비스의 기능 안정성 향상 (실험성) _[`issue #167`](http://issues.autojs6.com/167)_
* `개선` UiObject 및 UiObjectCollection 의 출력 형식
* `개선` Gradle JDK 버전이 요구 사항을 충족하지 않을 때 빌드 도구에서 업그레이드 알림
* `의존성` Gradle 버전 8.4 -> 8.5-rc-1 로 업그레이드
* `의존성` Commons IO 버전 2.14.0 -> 2.8.0 으로 다운그레이드
* `의존성` Jackson DataBind 버전 2.14.3 -> 2.13.3 으로 다운그레이드

# v6.4.1

###### 2023/11/02

* `수정` 빌드 도구가 알 수 없는 플랫폼에 적응하지 못하는 문제 (by [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #158`](http://pr.autojs6.com/158)_
* `수정` 스크립트 종료 시 애플리케이션이 충돌할 수 있는 문제 _[`issue #159`](http://issues.autojs6.com/159)_
* `수정` http 모듈에서 응답 객체의 body.contentType 반환 값 유형 오류 _[`issue #142`](http://issues.autojs6.com/142)_
* `수정` device.width 및 device.height 반환 데이터가 정확하지 않은 문제 _[`issue #160`](http://issues.autojs6.com/160)_
* `수정` 코드 편집기에서 길게 눌러 삭제할 때 애플리케이션이 충돌할 수 있는 문제 (테스트 수정) _[`issue #156`](http://issues.autojs6.com/156)_
* `수정` 코드 편집기에서 역방향으로 텍스트를 선택한 후 일반 작업을 수행할 때 애플리케이션이 충돌할 수 있는 문제
* `수정` 일부 장치에서 AutoJs6 애플리케이션 아이콘을 길게 눌렀을 때 바로가기 메뉴가 표시되지 않는 문제
* `수정` 일부 장치에서 프로젝트를 패키징할 때 확인 버튼을 클릭해도 반응이 없는 문제
* `수정` app.sendBroadcast 및 app.startActivity 에서 약칭 매개변수를 사용할 수 없는 문제
* `수정` floaty 모듈의 JsWindow#setPosition 등 메서드를 처음 호출할 때의 기능 이상
* `개선` ADB 명령어 실행을 지원하기 위해 Termux 관련 권한 추가 _[`issue #136`](http://issues.autojs6.com/136)_
* `개선` http 응답 객체에서 body.string/bytes 반복 호출 지원
* `개선` GitHub Actions 자동 패키징 지원 추가 (by [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #158`](http://pr.autojs6.com/158)_
* `개선` 빌드 도구가 Temurin 플랫폼에 적응
* `의존성` Gradle 버전 8.4-rc-3 -> 8.4 로 업그레이드
* `의존성` Android dx 버전 1.11 -> 1.14 로 업그레이드

# v6.4.0

###### 2023/10/30

* `추가` ocr 모듈이 Paddle Lite 엔진을 지원 (by [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #120`](http://pr.autojs6.com/120)_
* `추가` 패키징 기능이 내장 플러그인과 외부 플러그인을 모두 지원 (by [LZX284](https://github.com/LZX284)) _[`pr #151`](http://pr.autojs6.com/151)_
* `추가` WebSocket 모듈, WebSocket 통신에 사용 (참조: 프로젝트 문서 > [WebSocket](https://docs.autojs6.com/#/webSocketType))
* `추가` barcode/qrcode 모듈, 바코드/QR 코드 인식에 사용 (참조: 프로젝트 문서 > [바코드](https://docs.autojs6.com/#/barcode) / [QR 코드](https://docs.autojs6.com/#/qrcode))
* `추가` shizuku 모듈 (참고 프로젝트 문서 > [Shizuku](https://docs.autojs6.com/#/shizuku)) 및 홈 드로어 권한 스위치
* `추가` device.rotation/orientation 등 속성, 화면 방향 조회
* `추가` 내부 Java 클래스가 class 정적 속성 액세스를 지원
* `추가` Android 시스템 설정에서 앱 언어 전환 지원 (Android 13+)
* `추가` 설정에서 추가하거나 앱 아이콘을 길게 눌러 [앱 바로가기](https://developer.android.com/guide/topics/ui/shortcuts?hl=zh-cn) 활성화, 문서/설정 등 페이지 실행 가능
* `수정` 일부 PR 을 다시 병합하여 일부 스크립트가 정상적으로 종료되지 않는 문제 해결 (by [aiselp](https://github.com/aiselp)) _[`pr #75`](http://pr.autojs6.com/75)_ _[`pr #78`](http://pr.autojs6.com/78)_
* `수정` 패키징 애플리케이션에서 AutoJs6 의 새로운 API 를 사용할 수 없는 문제 (by [LZX284](https://github.com/LZX284)) _[`pr #151`](http://pr.autojs6.com/151)_ _[`issue #149`](http://issues.autojs6.com/149)_
* `수정` 패키징 애플리케이션이 야간 모드에서 스타일 이상 발생
* `수정` VSCode 플러그인이 파일을 로컬에 저장할 때 파일 확장명 정보 손실 문제
* `수정` 코루틴 기능을 사용하여 프로젝트를 실행할 때 애플리케이션이 충돌하는 문제
* `수정` 재시작 또는 애플리케이션 종료 시 플로팅 버튼이 위치 상태 정보를 기록하지 않는 문제
* `수정` 화면이 가로로 회전할 때 플로팅 버튼이 화면에서 넘치는 문제 _[`issue #90`](http://issues.autojs6.com/90)_
* `수정` 화면을 여러 번 회전하면 부동 버튼 좌표 및 화면 측면 방향을 복원하지 못하는 문제
* `수정` 장치 화면 방향이 변경될 때 업데이트된 장치 구성 정보를 가져올 수 없는 문제 _[`issue #153`](http://issues.autojs6.com/153)_
* `수정` 화면이 가로로 회전할 때 툴바 제목 폰트가 너무 작은 문제
* `수정` 화면이 가로로 회전할 때 애플리케이션 홈 탭이 너무 빽빽한 문제
* `수정` 일부 장치에서 메시지 플로팅 프레임이 누락되거나 중복 표시되는 문제
* `수정` 여러 스크립트가 동시에 실행될 때 메시지 플로팅 프레임이 가려질 수 있는 문제 _[`issue #67`](http://issues.autojs6.com/67)_
* `수정` 레이아웃을 브로드캐스트 메시지로 분석할 때 레이아웃을 클릭해도 메뉴가 나타나지 않거나 애플리케이션이 충돌하는 문제
* `수정` 두 번째 및 이후에 생성된 WebSocket 인스턴스가 정상적으로 리스너를 트리거하지 않는 문제
* `수정` importPackage 의 전역 리디렉션 메서드를 철회하여 특정 범위에서 패키지 가져오기 예외 방지 _[`issue #88`](http://issues.autojs6.com/88)_
* `수정` 로그 페이지에서 복사/내보내기 시 앱이 충돌할 수 있는 문제
* `개선` 로그 내보내기를 보내기로 이름 변경하고 실제 의미에 맞는 내보내기 기능 재구현
* `개선` 로그 보내기에서 항목이 너무 많으면 자동 자르기 및 안내 지원
* `개선` ocr 모듈이 ML Kit 및 Paddle Lite 엔진 모두 지원 (참조: 프로젝트 문서 > [광학 문자 인식](https://docs.autojs6.com/#/ocr?id=p-mode))
* `개선` 접근성 서비스 자동 시작 성공률 향상
* `개선` Kotlin 어노테이션 처리를 kapt 에서 KSP 로 전환
* `개선` 빌드 도구의 IntelliJ IDEA EAP 지원
* `개선` Java 배포 버전에 적응하여 '유효하지 않은 배포 버전' 문제 방지
* `개선` 빌드 도구가 IDE 및 관련 플러그인의 버전 다운그레이드 논리를 최적화하고 버전 예측 능력 향상
* `개선` VSCode 플러그인 1.0.7 에 적응
* `의존성` Rikka Shizuku 버전 13.1.5 추가
* `의존성` MLKit Barcode Scanning 버전 17.2.0 추가
* `의존성` Android SDK 버전 33 -> 34 로 업그레이드
* `의존성` OpenCV 버전 4.5.5 -> 4.8.0 으로 업그레이드 (Ref to [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `의존성` Gradle 버전 8.3-rc-1 -> 8.4-rc-3 로 업그레이드
* `의존성` Apache Commons Lang3 버전 3.12.0 -> 3.13.0 으로 업그레이드
* `의존성` Glide 버전 4.15.1 -> 4.16.0 으로 업그레이드
* `의존성` Android Analytics 버전 14.3.0 -> 14.4.0 으로 업그레이드
* `의존성` AndroidX WebKit 버전 1.7.0 -> 1.8.0 으로 업그레이드
* `의존성` AndroidX Preference 버전 1.2.0 -> 1.2.1 으로 업그레이드
* `의존성` AndroidX Annotation 버전 1.6.0 -> 1.7.0 으로 업그레이드
* `의존성` AndroidX RecyclerView 버전 1.3.0 -> 1.3.2 업그레이드
* `의존성` Android Material 버전 1.9.0 -> 1.10.0 으로 업그레이드
* `의존성` AndroidX AppCompat 버전 1.4.2 -> 1.6.1 으로 업그레이드
* `의존성` Commons IO 버전 2.8.0 -> 2.14.0 으로 업그레이드
* `의존성` Jackson DataBind 버전 2.13.3 -> 2.14.3 으로 업그레이드
* `의존성` Zeugma Solutions LocaleHelper 버전 1.5.1 제거

# v6.3.3

###### 2023/07/21

* `추가` 코드 편집기의 코드 주석 기능 (by [little-alei](https://github.com/little-alei)) _[`pr #98`](http://pr.autojs6.com/98)_
* `추가` auto.stateListener 속성, 접근성 서비스 연결 상태 감시 (by [little-alei](https://github.com/little-alei)) _[`pr #98`](http://pr.autojs6.com/98)_
* `추가` UiObject#nextSibling/lastChild/offset 등 메서드, 요소 탐색에 사용 (참조: 프로젝트 문서 > [요소 노드](https://docs.autojs6.com/#/uiObjectType))
* `수정` VSCode 플러그인이 스크립트 문자열의 총 길이가 네 자리 십진수 이상일 때 데이터를 분석하지 못하는 문제 _[`issue #91`](http://issues.autojs6.com/91)_ _[`issue #93`](http://issues.autojs6.com/93)_ _[`issue #100`](http://issues.autojs6.com/100)_ _[`issue #109`](http://issues.autojs6.com/109)_
* `수정` VSCode 플러그인에서 파일을 정상 저장하지 못하는 문제 _[`issue #92`](http://issues.autojs6.com/92)_ _[`issue #94`](http://issues.autojs6.com/94)_
* `수정` 플로팅 버튼 메뉴 항목 '접근성 서비스 관리' 클릭 후 페이지 이동이 발생하지 않는 문제
* `수정` runtime.requestPermissions 메서드가 누락된 문제 _[`issue #104`](http://issues.autojs6.com/104)_
* `수정` events.emitter 가 MainThreadProxy 매개변수를 지원하지 않는 문제 _[`issue #103`](http://issues.autojs6.com/103)_
* `수정` 코드 편집기에서 코드 포맷팅이 되지 않는 문제 _[`pr #78`](http://pr.autojs6.com/78)_
* `수정` JavaAdapter 사용 시 ClassLoader 호출 스택 오버플로우 문제 _[`issue #99`](http://issues.autojs6.com/99)_ _[`issue #110`](http://issues.autojs6.com/110)_
* `개선` 모듈 작용 범위 조정 (by [aiselp](https://github.com/aiselp)) _[`pr #75`](http://pr.autojs6.com/75)_ _[`pr #78`](http://pr.autojs6.com/78)_
* `개선` 출시 버전 애플리케이션 실행 시 서명 검증 제거 (by [LZX284](https://github.com/LZX284)) _[`pr #81`](http://pr.autojs6.com/81)_
* `개선` 코드 편집기의 코드 주석 기능 동작, 스타일 및 커서 위치 처리 _[`pr #98`](http://pr.autojs6.com/98)_ 기반
* `개선` 코드 주석 메뉴 항목 추가 _[`pr #98`](http://pr.autojs6.com/98)_ 기반
* `개선` VSCode 플러그인 1.0.6 에 적응
* `개선` UiObject#parent 메서드에 단계 매개변수 지원 추가 (참고 프로젝트 문서 > [컨트롤 노드](https://docs.autojs6.com/#/uiObjectType))
* `의존성` Gradle 버전 8.2 -> 8.3-rc-1 로 업그레이드

# v6.3.2

###### 2023/07/06

* `추가` crypto 모듈, 데이터 암호화/복호화에 사용 (참조: 프로젝트 문서 > [암호](https://docs.autojs6.com/#/crypto)) _[`issue #70`](http://issues.autojs6.com/70)_
* `추가` UI 모드의 textswitcher/viewswitcher/viewflipper/numberpicker/video/search 등 요소
* `추가` 로그 페이지의 복사/내보내기 등 기능 _[`issue #76`](http://issues.autojs6.com/76)_
* `추가` 클라이언트 모드에 IP 주소 히스토리 기능 추가
* `수정` 클라이언트 모드가 자동 연결되거나 서버 모드가 자동으로 시작된 후 IP 주소 정보를 표시하지 않는 문제
* `수정` 클라이언트 모드 및 서버 모드 연결 후 언어 또는 다크 모드를 변경할 때 연결이 끊기고 다시 연결할 수 없는 문제
* `수정` 클라이언트 모드에서 대상 주소 입력 시 사용자 지정 포트를 사용할 수 없는 문제
* `수정` 클라이언트 모드에서 대상 주소 입력 시 일부 문자가 AutoJs6 를 충돌시키는 문제
* `수정` VSCode 플러그인의 원격 명령 해석 실패로 인해 명령이 응답하지 못하는 문제 (실험적 수정)
* `수정` Android 7.x 에서 새로운 버전을 발견했을 때 버전 세부 정보를 가져올 수 없는 문제
* `수정` images.pixel 이 접근성 서비스의 스크린샷 픽셀 색상을 가져오지 못하는 문제 _[`issue #73`](http://issues.autojs6.com/73)_
* `수정` UI 모드에서 Android 네이티브 컨트롤 (대문자로 시작하는) 이 사전 설정된 컨트롤 속성을 사용할 수 없는 문제
* `수정` runtime.loadDex/loadJar 가 여러 파일을 로드할 때 첫 번째 파일만 유효한 문제 _[`issue #88`](http://issues.autojs6.com/88)_
* `수정` 일부 기기에서 애플리케이션 설치 후 런처에 문서 아이콘만 표시되는 문제 (실험적 수정) _[`issue #85`](http://issues.autojs6.com/85)_
* `개선` VSCode 플러그인 1.0.5 에 맞춤
* `개선` 클라이언트 모드에서 연결 과정 중 홈 화면 드로어 하위 제목에 대상 IP 주소 표시
* `개선` 클라이언트 모드에서 대상 주소 입력 시 잘못된 입력에 대한 경고 메시지 표시
* `개선` 클라이언트 모드에서 소프트키보드 Enter 키를 사용하여 연결 지원
* `개선` 서버 모드가 시작된 후 항상 활성 상태 유지 (수동으로 종료하거나 애플리케이션 프로세스가 종료될 때까지) _[`issue #64`](http://issues.autojs6.com/64#issuecomment-1596990158)_
* `개선` AutoJs6 와 VSCode 플러그인의 양방향 버전 검출 및 비정상 감지 결과 경고 _[`issue #89`](http://issues.autojs6.com/89)_
* `개선` cheerio 모듈 지원 (Refer to [aiselp](https://github.com/aiselp/AutoX/commit/7176f5ad52d6904383024fb700bf19af75e22903)) _[`issue #65`](http://issues.autojs6.com/65)_
* `개선` JsWebSocket 인스턴스에서 rebuild로 인스턴스를 재생성하고 연결 지원 _[`issue #69`](http://issues.autojs6.com/69)_
* `개선` base64 모듈이 number 배열 및 Java 바이트 배열을 주요 인수로 인코딩/디코딩할 수 있도록 지원
* `개선` JavaMail for Android 지원 추가 _[`issue #71`](http://issues.autojs6.com/71)_
* `개선` 버전 업데이트 정보를 가져올 때 Blob 데이터 유형을 사용하여 프록시 없는 네트워크 환경 적응성 향상
* `개선` SMS 데이터 읽기 권한 (android.permission.READ_SMS) 추가 (기본 비활성화)
* `개선` findMultiColors 메서드 내부 구현 (by [LYS86](https://github.com/LYS86)) _[`pr #72`](http://pr.autojs6.com/72)_
* `개선` runtime.loadDex/loadJar/load 가 디렉토리 단위로 로드하거나 여러 파일을 동시에 로드할 수 있도록 지원
* `의존성` LeakCanary 버전 2.11 -> 2.12 업그레이드
* `의존성` Android Analytics 버전 14.2.0 -> 14.3.0 업그레이드
* `의존성` Gradle 버전 8.2-milestone-1 -> 8.2 업그레이드

# v6.3.1

###### 2023/05/26

* `추가` 알림 권한 및 홈 화면 드로어 스위치 추가 _[`issue #55`](http://issues.autojs6.com/55)_
* `추가` UI 모드가 간단한 Android 레이아웃 해석 지원 (참조 예제 코드 > 레이아웃 > 간단한 Android 레이아웃)
* `추가` UI 모드의 console/imagebutton/ratingbar/switch/textclock/togglebutton 등 요소
* `추가` UI 모드의 컨트롤 색상 값이 [OmniColor](https://docs.autojs6.com/#/omniTypes?id=omnicolor) 유형 지원 (예: color="orange")
* `추가` UI 모드의 컨트롤이 attr 메서드를 통해 속성 설정 완전히 지원 (예: ui.text.attr('color', 'blue'))
* `추가` UI 모드의 컨트롤이 부울 속성 값을 기본 형식으로 지원 (예: clickable="true" 는 clickable 또는 isClickable 로 축약 가능)
* `추가` button 컨트롤이 isColored 및 isBorderless 부울 속성 지원
* `추가` console.resetGlobalLogConfig 메서드, 전역 로그 설정 초기화
* `추가` web.newWebSocket 메서드, WebSocket 인스턴스 생성 (참조: 프로젝트 문서 > [Web](https://docs.autojs6.com/#/web?id=m-newwebsocket))
* `수정` 파일 관리자에서 폴더 정렬이 비정상인 문제
* `수정` floaty 모듈로 생성된 플로팅 윈도우가 스타일 및 위치 조정을 할 수 없는 문제 _[`issue #60`](http://issues.autojs6.com/60)_
* `수정` floaty 모듈로 생성된 플로팅 윈도우가 시스템 상태바와 겹치는 문제
* `수정` http.postMultipart 메서드가 제대로 작동하지 않는 문제 _[`issue #56`](http://issues.autojs6.com/56)_
* `수정` Android 7.x 에서 스크립트를 실행할 수 없는 문제 _[`issue #61`](http://issues.autojs6.com/61)_
* `수정` sign.property 파일이 없을 때 프로젝트를 빌드할 수 없는 문제
* `수정` 최신 버전의 Android 시스템에서 AutoJs6 가 백그라운드로 전환 시 전면 알림 권한이 없어 충돌하는 문제 (API >= 33)
* `수정` console.show 메서드 호출 후 로그 창에서 FAB 버튼 클릭 시 로그를 지울 수 없는 문제
* `수정` 스크립트 편집기 디버깅 중 prototype NullPointerException 발생 문제
* `수정` 스크립트 편집기에서 스크립트가 원본 위치 대신 캐시 폴더에서 실행되어 내용 손실 가능성 방지
* `수정` 레이아웃 계층 분석 도구의 계층 색상 줄이 너무 많을 경우 컨트롤 이름 표시 문제 _[`issue #46`](http://issues.autojs6.com/46)_
* `개선` 레이아웃 분석 플로팅 윈도우에 종료 버튼 추가 _[`issue #63`](http://issues.autojs6.com/63)_
* `개선` 스크립트 절대 경로가 짧은 형식으로 표시되어 텍스트 길이를 줄이고 가독성 향상
* `개선` Error 를 Exception 으로 교체하여 예외 발생 시 AutoJs6 애플리케이션 충돌 방지
* `개선` View 바인딩 방식을 ButterKnife 에서 View Binding 으로 전환 _[`issue #48`](http://issues.autojs6.com/48)_
* `개선` 서버 모드가 비정상 종료될 경우 AutoJs6 시작 시 자동으로 시작 _[`issue #64`](http://issues.autojs6.com/64)_
* `개선` 클라이언트 모드가 비정상 종료될 경우 AutoJs6 시작 시 마지막으로 연결된 히스토리 주소로 자동 연결
* `의존성` LeakCanary 버전 2.10 -> 2.11 업그레이드
* `의존성` Android Material 버전 1.8.0 -> 1.9.0 업그레이드
* `의존성` AndroidX WebKit 버전 1.6.1 -> 1.7.0 업그레이드
* `의존성` OkHttp3 버전 3.10.0 -> 5.0.0-alpha.9 -> 5.0.0-alpha.11 업그레이드
* `의존성` MLKit Text Recognition Chinese 버전 16.0.0-beta6 -> 16.0.0 업그레이드

# v6.3.0

###### 2023/04/29

* `추가` ocr 모듈, 광학 문자 인식에 사용 (참조: 프로젝트 문서 > [광학 문자 인식](https://docs.autojs6.com/#/ocr)) _[`issue #8`](http://issues.autojs6.com/8)_
* `추가` notice 모듈, 알림 전송 (참조: 프로젝트 문서 > [알림](https://docs.autojs6.com/#/notice))
* `추가` s13n 모듈, 데이터 표준화 (참조: 프로젝트 문서 > [표준화](https://docs.autojs6.com/#/s13n))
* `추가` Color 클래스, 색상 객체 생성 및 조작 (참조: 프로젝트 문서 > [Color 클래스](https://docs.autojs6.com/#/colorType))
* `추가` colors.setPaintColor 메서드, android.graphics.Paint 색상 설정 (참조: 프로젝트 문서 > [색상](https://docs.autojs6.com/#/color?id=m-setpaintcolor))
* `추가` 앱 포그라운드 실행 중 화면 켜짐 유지 기능과 설정
* `추가` 독립 문서 런처, 앱 문서 읽기에 사용 (설정에서 숨기기/표시 지원)
* `수정` colors.toString 메서드 기능 오류
* `수정` colors.material 색상 공간의 색상 상수 할당 오류
* `수정` app.openUrl 메서드 자동 프로토콜 접두사 추가 기능 오류
* `수정` app.viewFile/editFile 의 인수로 지정된 파일이 존재하지 않을 때 발생하는 비정상 동작
* `수정` pickup 메서드의 콜백 함수가 호출되지 않는 문제
* `수정` bounds/boundsInside/boundsContains 선택자가 좁은 빈 사각형 (예를 들어, 경계가 뒤집힌 사각형) 을 제대로 필터링하지 못하는 문제 _[`issue #49`](http://issues.autojs6.com/49)_
* `수정` 접근성 서비스에서 높은 확률로 서비스 예외가 발생하는 문제 (실험적 수정)
* `수정` 레이아웃 분석에 표시되는 컨트롤 정보에 bounds 속성 값에 마이너스 기호가 쉼표로 대체되는 문제
* `수정` 테마를 변경하거나 언어를 변경한 후 홈 화면의 문서 탭을 클릭하거나 길게 클릭하면 애플리케이션이 충돌하는 문제
* `수정` 텍스트 편집기에서 두 손가락으로 글꼴 크기를 조정할 때 발생할 수 있는 흔들림 문제
* `수정` 빌드 스크립트의 일부 종속 요소를 다운로드하지 못하는 문제 (처음부터 통합됨) _[`issue #40`](http://issues.autojs6.com/40)_
* `수정` Tasker 에서 AutoJs6 작업 플러그인 (Action Plugin) 을 추가할 수 없는 문제 (실험적 수정) _[`issue #41`](http://issues.autojs6.com/41)_
* `수정` 높은 버전의 JDK 로 프로젝트를 컴파일할 때 ButterKnife 주석이 리소스 ID 를 해석하지 못하는 문제 _[`issue #48`](http://issues.autojs6.com/48)_
* `수정` images.medianBlur 의 size 파라미터 사용 방식이 문서와 일치하지 않는 문제
* `수정` engines 모듈이 스크립트의 전체 이름을 표시할 때 파일명과 확장자 사이에 점이 없어지는 문제
* `수정` 가중 RGB 거리 계산 알고리즘의 내부 구현에서 발생할 수 있는 계산 오류 (실험적 수정)
* `수정` console 모듈의 플로팅 윈도우 관련 메서드를 show 메서드 이전에 사용할 수 없는 문제
* `수정` console.setSize 등의 메서드가 적용되지 않는 문제 _[`issue #50`](http://issues.autojs6.com/50)_
* `수정` UI 모드의 날짜 선택 컨트롤에서 minDate 와 maxDate 속성이 날짜 형식을 제대로 해석하지 못하는 문제
* `수정` 스크립트 실행 후 빠르게 홈의 "작업" 탭 페이지로 전환할 때 동일한 실행 중인 작업이 두 개 나타나는 문제
* `수정` 다른 화면에서 파일 관리자로 돌아오면 화면 상태가 초기화될 수 있는 문제 _[`issue #52`](http://issues.autojs6.com/52)_
* `수정` 파일 관리자의 정렬 상태와 아이콘 표시 상태가 일치하지 않는 문제
* `개선` 파일 관리자에 파일/폴더 수정 시간 표시
* `개선` 파일 관리자의 정렬 유형 상태 기억
* `개선` README.md 에 프로젝트 컴파일 빌드 섹션 및 스크립트 개발 지원 섹션 추가 _[`issue #33`](http://issues.autojs6.com/33)_
* `개선` Gradle 빌드 스크립트가 JDK 버전 강제 다운그레이드를 지원 (fallback)
* `개선` Gradle 빌드 스크립트가 플랫폼 유형 및 버전에 따라 자동으로 적합한 빌드 도구 버전을 선택 (한정된 범위 내에서)
* `개선` images 모듈 관련 메서드의 영역 (region) 옵션 파라미터가 다양한 입력 방식을 지원 (참조 프로젝트 문서 > [올인원 유형](https://docs.autojs6.com/#/omniTypes?id=omniregion))
* `개선` app.startActivity 의 페이지 약어 파라미터에 pref/homepage/docs/about 등의 형식 지원 추가
* `개선` web 모듈의 전역 메서드를 모듈 자체에 매핑하여 사용성 향상 (참조 프로젝트 문서 > [월드 와이드 웹](https://docs.autojs6.com/#/web))
* `개선` web.newInjectableWebView 메서드의 내부 기본 구현에 자주 사용하는 WebView 설정 옵션 일부 추가
* `개선` colors 모듈에 다양한 변환 메서드 및 유틸리티 메서드를 추가하고, 더 많은 정적 상수 및 인수로 사용할 수 있는 색상 이름 추가
* `개선` console 모듈에 부동 콘솔의 다양한 스타일 설정 메서드 추가, build 빌더로 통합 설정 지원
* `개선` 부동 콘솔의 제목 영역을 끌어 창 위치 이동 지원
* `개선` 부동 콘솔이 스크립트 종료 후 지연 자동 닫기 지원
* `개선` 부동 콘솔 및 해당 Activity 창에서 두 손가락 확대/축소로 글꼴 크기 조정 지원
* `개선` http 모듈 관련 메서드는 타임아웃 옵션 매개변수 (timeout) 를 지원
* `의존성` 로컬화된 Auto.js APK Builder 버전 1.0.3
* `의존성` 로컬화된 MultiLevelListView 버전 1.1
* `의존성` 로컬화된 Settings Compat 버전 1.1.5
* `의존성` 로컬화된 Enhanced Floaty 버전 0.31
* `의존성` MLKit Text Recognition Chinese 버전 16.0.0-beta6 부가 추가
* `의존성` Gradle 버전 8.0-rc-1 -> 8.2-milestone-1 업그레이드
* `의존성` Android Material 버전 1.7.0 -> 1.8.0 업그레이드
* `의존성` Glide 버전 4.14.2 -> 4.15.1 업그레이드
* `의존성` Joda Time 버전 2.12.2 -> 2.12.5 업그레이드
* `의존성` Android Analytics 버전 14.0.0 -> 14.2.0 업그레이드
* `의존성` AndroidX WebKit 버전 1.5.0 -> 1.6.1 업그레이드
* `의존성` AndroidX RecyclerView 버전 1.2.1 -> 1.3.0 업그레이드
* `의존성` Zip4j 버전 2.11.2 -> 2.11.5 업그레이드
* `의존성` JUnit Jupiter 버전 5.9.2 -> 5.9.3 업그레이드
* `의존성` AndroidX Annotation 버전 1.5.0 -> 1.6.0 업그레이드
* `의존성` Jackson DataBind 버전 2.14.1 -> 2.14.2 업그레이드
* `의존성` Desugar JDK Libs 버전 2.0.0 -> 2.0.3 업그레이드

# v6.2.0

###### 2023/01/21

* `추가` 프로젝트 문서의 재설계 및 작성 (일부 완료)
* `추가` 스페인어/프랑스어/러시아어/아랍어/일본어/한국어/영어/중국어 번체 등 다국어 지원
* `추가` 작업 경로 설정 옵션에 경로 선택/기록/기본값 스마트 제안 기능 추가
* `추가` 파일 관리자에서 상위 디렉터리로 단계별 이동 지원 ("내부 저장소"까지)
* `추가` 파일 관리자가 임의 디렉토리를 작업 경로로 빠르게 설정 지원
* `추가` 업데이트 무시 및 무시 기록 관리 지원
* `추가` 텍스트 편집기가 두 손가락으로 글꼴 크기를 조절 지원
* `추가` UiSelector#idHex 선택자, 16진수 요소 ID로 필터링 (참조: 프로젝트 문서 > [선택자](https://docs.autojs6.com/#/uiSelectorType))
* `추가` UiSelector#action 선택자, 요소가 지원하는 동작으로 필터링 (참조: 프로젝트 문서 > [선택자](https://docs.autojs6.com/#/uiSelectorType))
* `추가` UiSelector#xxxMatch 등 Match 계열 선택자, 정규식 일치에 사용 (참조: 프로젝트 문서 > [선택자](https://docs.autojs6.com/#/uiSelectorType))
* `추가` UiSelector#pickup 선택자, 조건을 조합하여 요소 조회 (참조: 프로젝트 문서 > [선택자](https://docs.autojs6.com/#/uiSelectorType)) _[`issue #22`](http://issues.autojs6.com/22)_
* `추가` UiObject#detect 메서드, 요소 탐지에 사용 (참조: 프로젝트 문서 > [요소 노드](https://docs.autojs6.com/#/uiObjectType))
* `추가` UiObject#compass 메서드, 요소 탐색에 사용 (참조: 프로젝트 문서 > [요소 노드](https://docs.autojs6.com/#/uiObjectType)) _[`issue #23`](http://issues.autojs6.com/23)_
* `추가` wait 전역 메서드, 조건 대기에 사용 (참조: 프로젝트 문서 > [전역 객체](https://docs.autojs6.com/#/global?id=m-wait))
* `추가` cX/cY/cYx 전역 메서드, 좌표 배율 조정 (참조: 프로젝트 문서 > [전역 객체](https://docs.autojs6.com/#/global?id=m-cx))
* `추가` App 전역 형식, 앱 열거에 사용 (참조: 프로젝트 문서 > [앱 열거 클래스](https://docs.autojs6.com/#/appType))
* `추가` i18n 모듈, JavaScript 다국어 처리 (banana-i18n 기반) (참조: 프로젝트 문서 > 국제화)
* `수정` 소프트웨어 언어를 전환 후 발생할 수 있는 페이지 텍스트 깜박임 및 일부 페이지 버튼 기능 이상
* `수정` 작업 경로가 프로젝트일 때 소프트웨어 시작 후 프로젝트 도구 모음이 표시되지 않는 문제
* `수정` 작업 경로가 소프트웨어 언어 전환에 따라 자동 변경될 수 있는 문제 _[`issue #19`](http://issues.autojs6.com/19)_
* `수정` 예약 작업 시작 지연 현저 (테스트 수정) _[`issue #21`](http://issues.autojs6.com/21)_
* `수정` JavaScript 모듈명이 덮어쓰여지면서 존재하는 의존성을 가진 내부 모듈이 제대로 작동하지 않는 문제 _[`issue #29`](http://issues.autojs6.com/29)_
* `수정` 고버전 안드로이드 시스템에서 빠른 설정 패널의 관련 아이콘을 클릭한 후 패널이 자동으로 숨겨지지 않는 문제 (테스트 수정) _[`issue #7`](http://issues.autojs6.com/7)_
* `수정` 고버전 안드로이드 시스템에서 일부 페이지와 알림창 영역이 겹치지 않는 문제
* `수정` Android 10+에서 그리기 색상 설정 예제가 정상 실행되지 않는 문제
* `수정` 예제 코드인 "음악 관리"의 파일명을 "파일 관리"로 수정하고 정상 기능 복구
* `수정` 파일 관리자가 새로 고침 시 위치 이동 문제가 발생할 수 있는 문제
* `수정` ui 모듈 스코프 바인딩 오류로 인해 일부 UI 기반 스크립트가 컴포넌트 속성에 접근하지 못하는 문제
* `수정` 스크립트 녹화 후 입력 파일명 대화 상자가 외부 영역 클릭으로 인해 녹화 내용을 분실할 수 있는 문제
* `수정` 문서의 일부 챕터 제목이 화면 너비를 초과할 때 자동 줄 바꿈이 되지 않아 내용이 분실되는 문제
* `수정` 문서의 예제 코드 영역이 정상적으로 좌우로 슬라이드되지 않는 문제
* `수정` 문서 페이지를 새로 고침 시 예외적인 행동 및 새로 고침 취소 조작이 불가능한 문제 (테스트 수정)
* `수정` 애플리케이션 초기 설치 후 홈 화면의 드로어 나이트 모드 전환 관련 문제 해결
* `수정` 시스템 나이트 모드가 활성화될 때 애플리케이션 시작 후 강제 나이트 모드 적용 문제
* `수정` 나이트 모드 활성화 후 설정된 테마 색상이 적용되지 않는 문제
* `수정` 나이트 모드에서 일부 설정 옵션 텍스트와 배경색이 동일하여 읽기가 어려운 문제
* `수정` 안드로이드 7.x 시스템에서 나이트 모드 비활성화 시 내비게이션 버튼이 알아보기가 어려운 문제
* `수정` 정보 페이지의 기능 버튼 텍스트 길이가 너무 길어 텍스트가 완전히 표시되지 않는 문제
* `수정` 홈 화면 드로어 설정 항목 텍스트 길이가 길어 텍스트와 버튼이 겹치는 문제
* `수정` 홈 화면 드로어 권한 전환이 팝업 대화창 사라지 후 동기화되지 않는 문제가 발생할 수 있음
* `수정` Root 권한이 홈 화면 드로어 권한 전환 실패 시 ADB 도구 대화창이 계속 나타나지 않는 문제
* `수정` Root 권한이 처음 사용할 때 포인터 위치 표시가 권한이 없다고 나타나는 문제
* `수정` 아이콘 선택 페이지의 아이콘 요소가 제대로 배치되지 않는 문제
* `수정` 텍스트 편집기가 시작 중 나이트 모드 설정에 따라 깜박임이 발생할 수 있는 문제 (테스트 수정)
* `수정` 텍스트 편집기 글꼴 크기 설정 시 최대값이 제한되는 문제
* `수정` 일부 안드로이드 시스템에서 스크립트 실행 후 로그에서 실행 지속 시간 통계가 표시되지 않는 문제
* `수정` 플로팅 버튼 메뉴를 닫은 후 애플리케이션을 재시작할 때 플로팅 버튼이 여전히 표시되는 문제
* `수정` 레이아웃 계층 분석 중 리스트 항목을 길게 눌렀을 때 팝업 메뉴가 아래 화면에 넘치는 문제
* `수정` http.post 등의 메서드 요청이 닫히지 않는 예외
* `수정` colors.toString 메서드에서 Alpha 채널이 0 일 때 해당 채널 정보가 결과에서 손실되는 문제
* `개선` 자동 하위 호환성을 가능하게 하기 위해 Auto.js 4.x 버전의 공용 클래스 방향 재설정 (제한된 범위 내)
* `개선` 모든 프로젝트 모듈 병합하여 순환 참조 등 문제 회피 (임시 inrt 모듈 제거)
* `개선` Gradle 빌드 설정을 Groovy 에서 KTS 로 마이그레이션
* `개선` Rhino 예외 메시지에 다국어 지원 추가
* `개선` 홈 화면 드로어 권한 전환 오류 메시지 팝업
* `개선` 홈 화면 드로어 레이아웃이 상태바 하단에 맞춰 조정하여 상단 색상 막대와의 낮은 호환성 해결
* `개선` 클라이언트 및 서버가 연결되면 홈 화면 드로어에 해당 기기의 IP 주소 표시
* `개선` 업데이트/업데이트 다운로드/업데이트 알림 기능이 Android 7.x 시스템과 호환
* `개선` 설정 페이지의 재설계 (AndroidX 로 마이그레이션)
* `개선` 설정 페이지에서 설정 옵션을 길게 눌러 자세한 정보 확인 지원
* `개선` 야간 모드의 "시스템 따르기" 설정 (Android 9+)
* `개선` 애플리케이션 시작 화면 나이트 모드에 맞게 조정
* `개선` 테마 색상에 더 많은 Material Design Color (재료 설계 색상) 옵션 추가
* `개선` 홈화면 검색 창의 텍스트 힌트 텍스트의 나이트 모드 지원
* `개선` 대화상자/텍스트/FAB/AppBar/목록 항목 등의 야간 모드 대응
* `개선` 앱 아이콘에 숫자 식별자를 추가하여 다중 오픈소스 버전 공존 사용자 경험 개선
* `개선` 파일 관리자/작업 패널 등 리스트 항목 아이콘의 적정 경량화 및 테마 색 지원
* `개선` 문서/설정/정보/테마 색상/레이아웃 분석 등의 페이지 및 플로팅 버튼 메뉴의 나이트 모드 지원
* `개선` 플로팅 버튼 레이아웃 분석 버튼 클릭 시 직접 범위 분석 수행
* `개선` 레이아웃 분석 테마 자동 적용 (플로팅 창은 앱 테마를 따르고, 빠른 설정 패널은 시스템 테마를 따름)
* `개선` 페이지 레이아웃이 RTL (오른쪽에서 왼쪽) 레이아웃과 최대한 호환되도록 조정
* `개선` 정보 페이지에 아이콘 애니메이션 효과 추가
* `개선` 정보 페이지 저작권 선언 텍스트의 자동 연도 업데이트
* `개선` 초기 설치 후 적합한 작업 디렉토리를 자동으로 결정하고 설정
* `개선` 문서 페이지의 두 손가락 확대 기능 사용 제한하여 문서 내용 표시 오류 방지
* `개선` 작업 패널 리스트 항목이 상대 경로로 작업 이름 및 경로 표시를 간략화
* `개선` 텍스트 편집기 버튼 텍스트 적절하게 줄여 텍스트가 넘치지 않도록 지원
* `개선` 텍스트 편집기 글꼴 크기 설정에 기본값 복구 지원
* `개선` 플로팅 버튼 클릭 응답 속도 개선
* `개선` 레이아웃 컨트롤 정보 리스트를 사용 빈도에 따라 재배열
* `개선` 레이아웃 컨트롤 정보 클릭 시 선택자 유형에 따라 자동으로 출력 형식 최적화
* `개선` ui.R 및 auto.R 로 AutoJs6 의 리소스 ID 를 쉽게 얻을 수 있음
* `개선` 플로팅 창을 통해 파일 선택 시 뒤로 가기 키를 누르면 상위 디렉토리로 이동 지원 (창 닫지 않고)
* `개선` 클라이언트 모드에서 컴퓨터 주소 입력 시 숫자 유효성 검사 및 점 구분 기호 자동 변환 지원
* `개선` 일부 전역 객체 및 내장 모듈에 덮어쓰기 방지 추가 (프로젝트 문서 참조 > 전역 객체 > [덮어쓰기 방지](https://docs.autojs6.com/#/global?id=%e8%a6%86%e5%86%99%e4%bf%9d%e6%8a%a4))
* `개선` importClass 및 importPackage 문자열 매개변수 지원 및 가변 매개변수 지원
* `개선` ui.run 오류 시 예외 스택 추적 정보 출력 지원
* `개선` app 모듈의 응용 관련 메서드가 App 유형 매개변수 및 응용 별명 매개변수 지원
* `개선` app.startActivity 등이 url 옵션 매개변수 지원 (예제 코드 참조 > 응용 프로그램 > 인텐트)
* `개선` dialogs 모듈의 비동기 콜백 관련 메서드가 사전 채워진 매개변수 생략 지원
* `개선` device 모듈이 IMEI 또는 하드웨어 시리얼 번호를 얻지 못했을 때 null 을 반환 (예외 발생 X)
* `개선` console.show 로그 플로팅 창 텍스트 밝기 개선하여 내용 식별성 향상
* `개선` ImageWrapper#saveTo 상대 경로로 이미지 파일 저장 지원
* `개선` colors 전역 객체 재설계 및 HSV/HSL 등 색상 모드 지원 (참조: 프로젝트 문서 > [색상](https://docs.autojs6.com/#/color))
* `의존성` 로컬화된 Android Job 버전 1.4.3
* `의존성` 로컬화된 Android Plugin Client SDK For Locale 버전 9.0.0
* `의존성` 로컬화된 GitHub API 버전 1.306
* `의존성` JCIP Annotations 부가 추가 버전 1.0
* `의존성` AndroidX WebKit 부가 추가 버전 1.5.0
* `의존성` Commons IO 부가 추가 버전 2.8.0
* `의존성` Desugar JDK Libs 부가 추가 버전 2.0.0
* `의존성` Jackson DataBind 부가 추가 버전 2.13.3
* `의존성` Jaredrummler Android Device Names 부가 추가 버전 2.1.0
* `의존성` Jaredrummler Animated SVG View 부가 추가 버전 1.0.6
* `의존성` Jrummyapps ColorPicker 버전 2.1.7 을 Jaredrummler ColorPicker 버전 1.1.0 으로 교체
* `의존성` Android SDK 버전 32 -> 33 업그레이드
* `의존성` Gradle 버전 7.5-rc-1 -> 8.0-rc-1 업그레이드
* `의존성` Gradle 빌드 도구 버전 7.4.0-alpha02 -> 8.0.0-alpha09 업그레이드
* `의존성` Kotlin Gradle 플러그인 버전 1.6.10 -> 1.8.0-RC2 업그레이드
* `의존성` Android Material 버전 1.6.0 -> 1.7.0 업그레이드
* `의존성` AndroidX Annotation 버전 1.3.0 -> 1.5.0 업그레이드
* `의존성` AndroidX AppCompat 버전 1.4.1 -> 1.4.2 업그레이드
* `의존성` Android Analytics 버전 13.3.0 -> 14.0.0 업그레이드
* `의존성` Gson 버전 2.9.0 -> 2.10 업그레이드
* `의존성` Joda Time 버전 2.10.14 -> 2.12.1 업그레이드
* `의존성` Kotlinx Coroutines 버전 1.6.1-native-mt -> 1.6.1 업그레이드
* `의존성` OkHttp3 버전 3.10.0 -> 5.0.0-alpha.7 -> 5.0.0-alpha.9 업그레이드
* `의존성` Zip4j 버전 2.10.0 -> 2.11.2 업그레이드
* `의존성` Glide 버전 4.13.2 -> 4.14.2 업그레이드
* `의존성` JUnit Jupiter 버전 5.9.0 -> 5.9.1 업그레이드

# v6.1.1

###### 2022/05/31

* `추가` 업데이트 확인/업데이트 다운로드/업데이트 알림 기능 (설정 페이지 참조) (현재 Android 7.x 시스템 미지원)
* `수정` 애플리케이션이 Android 10 시스템에서 외부 저장소를 읽고 쓸 수 없는 문제 _[`issue #17`](http://issues.autojs6.com/17)_
* `수정` 코드 편집기 길게 누르기 시 앱이 충돌할 수 있는 문제 _[`issue #18`](http://issues.autojs6.com/18)_
* `수정` 코드 편집기 길게 누르기 메뉴의 "줄 삭제"/"줄 복사"가 작동하지 않는 문제
* `수정` 코드 편집기 옵션 메뉴의 "붙여넣기" 누락 문제
* `개선` 일부 예외 메시지를 문자열 리소스로 전환 (en/zh)
* `개선` 저장되지 않은 내용 대화 상자의 버튼 배치 조정 및 색상 차별화 추가
* `의존성` GitHub API 버전 1.306 추가
* `의존성` retrofit2-rxjava2-adapter 버전 1.0.0 을 adapter-rxjava2 버전 2.9.0 으로 교체

# v6.1.0

###### 2022/05/26 - 패키지명 변경, 주의하여 업그레이드

* `힌트` 앱 패키지명을 org.autojs.autojs6 으로 변경하여 오픈소스 Auto.js 앱 패키지명과의 충돌을 피합니다.
* `추가` 홈 서랍에 "미디어 프로젝션 권한" 스위치 (Root/ADB 방식) (상태 감지는 실험적)
* `추가` 파일 관리자가 숨김 파일/폴더 표시 지원 (참조: 설정 페이지)
* `추가` Root 강제 확인 기능 (참조: 설정 및 예제 코드)
* `추가` autojs 모듈, AutoJs6 관련 정보 조회 및 조작 (참조: 예제 코드 > AutoJs6)
* `추가` tasks 모듈, 예약 작업 관리 (참조: 예제 코드 > 작업)
* `추가` console.launch 메서드, 로그 페이지 열기
* `추가` util.morseCode 도구, 모스 부호 처리 (참조: 예제 코드 > 유틸리티 > 모스 부호)
* `추가` util.versionCodes 도구, Android 버전 정보 조회 (참조: 예제 코드 > 유틸리티 > Android 버전 정보 조회)
* `추가` util.getClass 등 메서드, Java 클래스와 클래스명 조회 (참조: 예제 코드 > 유틸리티 > 클래스와 클래스명 조회)
* `추가` timers.setIntervalExt 메서드, 조건부 주기 실행 (참조: 예제 코드 > 타이머 > 조건부 주기 실행)
* `추가` colors.toInt/rgba 등 메서드, 색상 변환 (참조: 예제 코드 > 이미지와 색상 > 기본 색상 변환)
* `추가` automator.isServiceRunning/ensureService 메서드, 접근성 서비스 확인 및 사용 가능 상태 확보
* `추가` automator.lockScreen 등 메서드, Android 9에 추가된 접근성 작업 (참조: 예제 코드 > 접근성 서비스 > Android 9 추가 기능)
* `추가` automator.headsethook 등 메서드, Android 11에 추가된 접근성 작업 (참조: 예제 코드 > 접근성 서비스 > Android 11 추가 기능)
* `추가` automator.captureScreen 메서드, 접근성 서비스의 화면 캡처 조회 (참조: 예제 코드 > 접근성 서비스 > 화면 캡처 조회)
* `추가` dialogs.build 메서드는 animation, linkify 등의 옵션 매개변수를 지원합니다 (샘플 코드 > 대화상자 > 맞춤형 대화상자 참조)
* `수정` dialogs.build 의 inputHint, itemsSelectedIndex 등의 옵션 매개변수가 비정상적으로 동작합니다
* `수정` JsDialog#on('multi_choice') 콜백 매개변수 기능 오류
* `수정` UiObject#parent().indexInParent() 항상 -1 을 반환하는 문제 _[`issue #16`](http://issues.autojs6.com/16)_
* `수정` Promise.resolve() 가 반환하는 Thenable 이 스크립트 종료 시 호출되지 않을 수 있는 문제
* `수정` 패키지명/클래스명의 오타 (boardcast -> broadcast/auojs -> autojs)
* `수정` 높은 Android 버전에서 images.requestScreenCapture가 앱 충돌을 일으킬 수 있는 문제 (API >= 31)
* `수정` 여러 스크립트가 동시에 images.requestScreenCapture를 호출하면 앱이 충돌할 수 있는 문제
* `수정` new RootAutomator() 호출 시 발생할 수 있는 멈춤 문제
* `개선` RootAutomator 는 Root 권한이 없을 때 인스턴스화되지 않습니다
* `개선` "앱 및 개발자 정보" 페이지 재설계
* `개선` 모든 내장 JavaScript 모듈 재구성
* `개선` 모든 Gradle 빌드 스크립트 재구성 및 공통 구성 스크립트 추가 (config.gradle)
* `개선` Gradle 빌드 도구 버전 관리 및 빌드 파일 자동 명명 지원
* `개선` Gradle 빌드 도구에 task 를 추가하여 빌드 파일에 CRC32 요약 부착 지원 (appendDigestToReleasedFiles)
* `개선` shell이 호출 예외를 직접 던지지 않고 반환 결과에 기록 (try/catch 불필요)
* `개선` Rhino 내장 JSON 을 사용하여 원래 json2 모듈 대체
* `개선` auto.waitFor 메서드의 시간 제한 인수 지원
* `개선` threads.start 메서드의 화살표 함수 인수 지원
* `개선` console.trace 메서드의 로그 수준 인수 지원 (참조: 예제 코드 > 콘솔 > 호출 스택 출력)
* `개선` 콘솔 글자에 Material Color를 적용하여 일반/야간 테마 가독성 향상
* `개선` device.vibrate의 패턴 진동 및 모스 부호 진동 지원 (참조: 예제 코드 > 장치 > 패턴 진동/모스 부호 진동)
* `개선` 외부 저장소 읽기/쓰기 권한을 높은 버전의 안드로이드 시스템에 적응 (API >= 30)
* `개선` 모든 ImageWrapper 인스턴스를 약한 참조로 저장하고 스크립트 종료 시 자동으로 회수 (실험적)
* `의존성` CircleImageView 버전 3.1.0 추가
* `의존성` Android Analytics 버전 13.1.0 -> 13.3.0 업그레이드
* `의존성` Gradle 빌드 도구 버전 7.3.0-alpha06 -> 7.4.0-alpha02 업그레이드
* `의존성` Android Job 버전 1.4.2 -> 1.4.3 업그레이드
* `의존성` Android Material 버전 1.5.0 -> 1.6.0 업그레이드
* `의존성` CrashReport 버전 2.6.6 -> 4.0.4 업그레이드
* `의존성` Glide 버전 4.13.1 -> 4.13.2 업그레이드
* `의존성` Joda Time 버전 2.10.13 -> 2.10.14 업그레이드
* `의존성` Kotlin Gradle 플러그인 버전 1.6.10 -> 1.6.21 업그레이드
* `의존성` Kotlinx Coroutines 버전 1.6.0 -> 1.6.1-native-mt 업그레이드
* `의존성` LeakCanary 버전 2.8.1 -> 2.9.1 업그레이드
* `의존성` OkHttp3 버전 5.0.0-alpha.6 -> 5.0.0-alpha.7 업그레이드
* `의존성` Rhino 엔진 버전 1.7.14 -> 1.7.15-SNAPSHOT 업그레이드
* `의존성` Zip4j 버전 2.9.1 -> 2.10.0 업그레이드
* `의존성` Groovy JSON 버전 3.0.8 제거
* `의존성` Kotlin Stdlib JDK7 버전 1.6.21 제거

# v6.0.3

###### 2022/03/19

* `추가` 다국어 전환 기능 (아직 완벽하지 않음)
* `추가` recorder 모듈, 시간 측정에 사용 (참조: 예제 코드 > 시간 측정기)
* `추가` 접근성 서비스를 "보안 설정 수정 권한"으로 자동 활성화하며 대응 설정 스위치 제공
* `수정` 빠른 설정 패널에서 관련 아이콘을 클릭하고 나서 패널이 자동으로 닫히지 않는 문제 (임시 수정) _[`issue #7`](http://issues.autojs6.com/7)_
* `수정` toast 강제 표시 매개변수 사용 시 AutoJs6 가 충돌할 수 있는 문제
* `수정` Socket 데이터 전송 시 헤더 정보가 불완전할 때 AutoJs6 가 충돌할 수 있는 문제
* `개선` AutoJs6 시작 또는 재시작 시 옵션 설정에 따라 자동으로 접근성 서비스 활성화
* `개선` 플로팅 버튼 스위치를 활성화하면 접근성 서비스 자동 활성화 시도
* `개선` 모든 리소스 파일에 해당하는 영문 번역 추가
* `개선` 홈 서랍 배치를 조정하고 항목 간 간격 축소
* `개선` 홈 드로어에 전경 서비스 상태 스위치 동기화 추가
* `개선` 홈 드로어 확장 시 필요에 따라 스위치 상태를 즉시 동기화
* `개선` 포인터 위치 표시 상태 감지 및 결과 표시 추가
* `개선` 64 비트 운영 체제 지원 (Ref to [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `개선` 플로팅 버튼 초기화 시 투명도 설정을 즉시 적용 (클릭 후에 적용 필요 없음)
* `개선` 파일 내용 재설정 시 샘플 코드 파일인지 여부 감지 및 결과 알림 추가
* `개선` 번들 플러그인 다운로드 주소 GitHub -> JsDelivr 로 이전
* `의존성` Zeugma Solutions LocaleHelper 버전 1.5.1 추가
* `의존성` Android SDK 버전 31 -> 32 업그레이드
* `의존성` Kotlinx Coroutines 버전 1.6.0-native-mt -> 1.6.0 업그레이드
* `의존성` OpenCV 버전 3.4.3 -> 4.5.4 -> 4.5.5 (Ref to [TonyJiangWJ](https://github.com/TonyJiangWJ)) 업그레이드
* `의존성` OkHttp3 버전 3.10.0 -> 5.0.0-alpha.4 -> 5.0.0-alpha.6 업그레이드
* `의존성` Gradle 빌드 도구 버전 7.2.0-beta01 -> 7.3.0-alpha06 업그레이드
* `의존성` Auto.js-ApkBuilder 버전 1.0.1 -> 1.0.3 업그레이드
* `의존성` Glide Compiler 버전 4.12.0 -> 4.13.1 업그레이드
* `의존성` Gradle 버전 7.4-rc-2 -> 7.4.1 업그레이드
* `의존성` Gson 버전 2.8.9 -> 2.9.0 업그레이드
* `의존성` Android Material 버전 1.6.0-alpha02 -> 1.5.0 다운그레이드

# v6.0.2

###### 2022/02/05

* `추가` images.bilateralFilter 메서드, 이미지 양방향 필터 처리
* `수정` 여러 번 toast 호출 시 마지막 호출만 적용되는 문제
* `수정` toast.dismiss가 작동하지 않을 수 있는 문제
* `수정` 클라이언트 모드 및 서버 모드 스위치가 정상적으로 작동하지 않을 수 있는 문제
* `수정` 클라이언트 모드 및 서버 모드 스위치 상태가 정상적으로 새로 고침되지 않는 문제
* `수정` Android 7.x 에서 UI 모드 텍스트 요소 분석 오류 (Ref to [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`issue #4`](http://issues.autojs6.com/4)_ _[`issue #9`](http://issues.autojs6.com/9)_
* `개선` sleep이 던지는 ScriptInterruptedException 무시
* `의존성` AndroidX AppCompat (Legacy) 버전 1.0.2 추가
* `의존성` AndroidX AppCompat 버전 1.4.0 -> 1.4.1 업그레이드
* `의존성` AndroidX Preference 버전 1.1.1 -> 1.2.0 업그레이드
* `의존성` Rhino 엔진 버전 1.7.14-SNAPSHOT -> 1.7.14 업그레이드
* `의존성` OkHttp3 버전 3.10.0 -> 5.0.0-alpha.3 -> 5.0.0-alpha.4 업그레이드
* `의존성` Android Material 버전 1.6.0-alpha01 -> 1.6.0-alpha02 업그레이드
* `의존성` Gradle 빌드 도구 버전 7.2.0-alpha06 -> 7.2.0-beta01 업그레이드
* `의존성` Gradle 버전 7.3.3 -> 7.4-rc-2 업그레이드

# v6.0.1

###### 2022/01/01

* `추가` VSCode 플러그인 지원 클라이언트 (LAN) 및 서버 (LAN/ADB) 방식 연결 지원 (참조 [Auto.js Pro](https://g.pro.autojs.org/))
* `추가` base64 모듈, Base64 인코딩/디코딩에 사용 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `추가` isInteger/isNullish/isObject/isPrimitive/isReference 전역 메서드, 형식 판단에 사용
* `추가` Object.getOwnPropertyDescriptors 호환 구현 (polyfill)
* `추가` Array.prototype.flat 호환 구현 (polyfill)
* `개선` global.sleep 메서드의 무작위 범위 및 음수 인수 지원
* `개선` global.toast 메서드의 지속 시간 설정, 강제 덮어쓰기 및 dismiss 작업 지원
* `개선` 패키지명 객체 전역화 (okhttp3/androidx/de)
* `의존성` Android Material 버전 업그레이드 1.5.0-beta01 -> 1.6.0-alpha01
* `의존성` Gradle 빌드 도구 버전 업그레이드 7.2.0-alpha04 -> 7.2.0-alpha06
* `의존성` Kotlinx Coroutines 버전 업그레이드 1.5.2-native-mt -> 1.6.0-native-mt
* `의존성` Kotlin Gradle 플러그인 버전 업그레이드 1.6.0 -> 1.6.10
* `의존성` Gradle 버전 7.3 -> 7.3.3 업그레이드

# v6.0.0

###### 2021/12/01

* `추가` 홈 드로어 하단에 앱 재시작 버튼 추가
* `추가` 홈 서랍의 "배터리 최적화 무시"/"다른 앱 위에 표시" 등 스위치
* `수정` 앱 초기 설치 후 일부 영역의 테마 색상 렌더링 이상 문제
* `수정` sign.property 파일이 없을 때 프로젝트를 빌드할 수 없는 문제
* `수정` 일회성 작업의 달 저장 및 불러오기 오류
* `수정` 앱 설정 페이지의 토글 색상이 테마 변경에 따르지 않는 문제
* `수정` 패키지 플러그인 및 패키지 플러그인 다운로드 주소 인식 불가 문제
* `수정` 홈 드로어 "사용 상황 권한 확인" 스위치 상태가 동기화되지 않을 수 있는 문제
* `수정` TemplateMatching.fastTemplateMatching 의 잠재적인 Mat 메모리 누수 문제
* `개선` ViewUtil.getStatusBarHeight 호환성 향상
* `개선` 홈 드로어 사용자 로그인 관련 모듈 제거 및 레이아웃 자리 비우기
* `개선` 홈의 커뮤니티/마켓 탭을 제거하고 레이아웃 정렬 개선
* `개선` 일부 설정 옵션의 기본 토글 상태 변경
* `개선` 정보 페이지에 SinceDate 추가 및 저작권 표기 개선
* `개선` JSON 모듈을 2017-06-12 버전으로 업그레이드하고 cycle.js 통합
* `개선` 앱 포그라운드시 자동 업데이트 확인 기능 제거 및 업데이트 확인 관련 버튼 삭제
* `개선` AppOpsKt#isOpPermissionGranted 내부 코드 로직 개선
* `개선` ResourceMonitor 에서 ReentrantLock 사용 안전성 개선 (참조 [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `개선` Maven Central 등의 저장소를 사용하여 JCenter 저장소 대체
* `개선` 중복된 로컬 라이브러리 파일을 분리 및 제거
* `의존성` CrashReport 버전 2.6.6 로컬화
* `의존성` MutableTheme 버전 1.0.0 로컬화
* `의존성` AndroidX Preference 버전 1.1.1 추가
* `의존성` AndroidX SwipeRefreshLayout 버전 1.1.0 추가
* `의존성` Android SDK 버전 28 -> 30 -> 31 업그레이드
* `의존성` Android Analytics 버전 업그레이드 7.0.0 -> 13.1.0
* `의존성` Android Annotations 버전 업그레이드 4.5.2 -> 4.8.0
* `의존성` Gradle 빌드 도구 버전 업그레이드 3.2.1 -> 4.1.0 -> 7.0.3 -> 7.2.0-alpha04
* `의존성` Android Job 버전 업그레이드 1.2.6 -> 1.4.2
* `의존성` Android Material 버전 업그레이드 1.1.0-alpha01 -> 1.5.0-beta01
* `의존성` AndroidX MultiDex 버전 업그레이드 2.0.0 -> 2.0.1
* `의존성` Apache Commons Lang3 버전 업그레이드 3.6 -> 3.12.0
* `의존성` AndroidX AppCompat 버전 1.0.2 -> 1.4.0 업그레이드
* `의존성` ButterKnife Gradle 플러그인 버전 업그레이드 9.0.0-rc2 -> 10.2.1 -> 10.2.3
* `의존성` ColorPicker 버전 업그레이드 2.1.5 -> 2.1.7
* `의존성` Espresso Core 버전 업그레이드 3.1.1-alpha01 -> 3.5.0-alpha03
* `의존성` EventBus 버전 3.0.0 -> 3.2.0 업그레이드
* `의존성` Glide Compiler 버전 업그레이드 4.8.0 -> 4.12.0
* `의존성` Gradle Build Tool 버전 업그레이드 29.0.2 -> 30.0.2
* `의존성` Gradle 버전 4.10.2 -> 6.5 -> 7.0.2 -> 7.3 업그레이드
* `의존성` Groovy-Json 플러그인 버전 업그레이드 3.0.7 -> 3.0.8
* `의존성` Gson 버전 업그레이드 2.8.2 -> 2.8.9
* `의존성` Java 버전 업그레이드 8 -> 11 -> 16
* `의존성` Joda Time 버전 업그레이드 2.9.9 -> 2.10.13
* `의존성` JUnit 버전 4.12 -> 4.13.2 업그레이드
* `의존성` Kotlin Gradle 플러그인 버전 업그레이드 1.3.10 -> 1.4.10 -> 1.6.0
* `의존성` Kotlinx Coroutines 버전 업그레이드 1.0.1 -> 1.5.2-native-mt
* `의존성` LeakCanary 버전 업그레이드 1.6.1 -> 2.7
* `의존성` LicensesDialog 버전 업그레이드 1.8.1 -> 2.2.0
* `의존성` Material Dialogs 버전 업그레이드 0.9.2.3 -> 0.9.6.0
* `의존성` OkHttp3 버전 업그레이드 3.10.0 -> 5.0.0-alpha.2 -> 5.0.0-alpha.3
* `의존성` ReactiveX RxJava2 RxAndroid 버전 2.0.1 -> 2.1.1 업그레이드
* `의존성` ReactiveX RxJava2 버전 2.1.2 -> 2.2.21 업그레이드
* `의존성` Retrofit2 Converter Gson 버전 업그레이드 2.3.0 -> 2.9.0
* `의존성` Retrofit2 Retrofit 버전 업그레이드 2.3.0 -> 2.9.0
* `의존성` Zip4j 버전 업그레이드 1.3.2 -> 2.9.1
* `의존성` Rhino 엔진 버전 업그레이드 1.7.7.2 -> 1.7.13 -> 1.7.14-SNAPSHOT
* `의존성` OpenCV 버전 업그레이드 3.4.3 -> 4.5.4