#!/usr/bin/env python3
"""
Builds the Starfish4a bundled Korean (ko) language pack for OctoPrint 2.x.

Outputs:
  - tools/octoprint-ko/messages.po
  - app/src/main/assets/octoprint_translations/ko/meta.yaml
  - app/src/main/assets/octoprint_translations/ko/LC_MESSAGES/messages.mo

Verified automatically with Python's stdlib `gettext.GNUTranslations` and
placeholder integrity checks.
"""

import array
import gettext
import io
import os
import re
import struct
import sys

ROOT_DIR = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT_KO_DIR = os.path.join(
    ROOT_DIR, "app", "src", "main", "assets", "octoprint_translations", "ko"
)
OUT_MO_PATH = os.path.join(OUT_KO_DIR, "LC_MESSAGES", "messages.mo")
OUT_META_PATH = os.path.join(OUT_KO_DIR, "meta.yaml")
OUT_PO_PATH = os.path.join(os.path.dirname(__file__), "messages.po")

HEADER = (
    "Project-Id-Version: OctoPrint 2.0.3 (Starfish4a Korean Pack)\n"
    "POT-Creation-Date: 2026-12-27 00:00+0000\n"
    "PO-Revision-Date: 2026-12-27 00:00+0900\n"
    "Last-Translator: Starfish4a\n"
    "Language-Team: Korean\n"
    "Language: ko\n"
    "MIME-Version: 1.0\n"
    "Content-Type: text/plain; charset=UTF-8\n"
    "Content-Transfer-Encoding: 8bit\n"
    "Plural-Forms: nplurals=1; plural=0;\n"
)

# Exact msgid -> Korean msgstr pairs verified against OctoPrint 2.0.3 messages.pot
TRANSLATIONS: dict[str, str] = {
    # =========================================================================
    # 1. Setup Wizard (초기 설정 마법사)
    # =========================================================================
    "Setup Wizard": "설정 마법사",
    "Start": "시작",
    "Hello!": "안녕하세요!",
    "\n    Thank you for installing OctoPrint!\n": "\n    OctoPrint를 설치해 주셔서 감사합니다!\n",
    (
        "\n    This wizard will guide you through the final steps to get your OctoPrint instance all set up and ready to go. We'll\n"
        "    get you printing in no time!\n"
    ): (
        "\n    이 마법사는 OctoPrint 초기 설정을 마무리하고 바로 출력을 시작할 수 있도록 안내합니다.\n"
        "    잠시만 설정하면 곧바로 3D 출력을 시작할 수 있습니다!\n"
    ),
    "\n                                        <strong>Mandatory Step!</strong> You need to fill this out now.\n                                    ": (
        "\n                                        <strong>필수 단계!</strong> 지금 설정을 완료해야 합니다.\n                                    "
    ),
    "Next": "다음",
    "Previous": "이전",
    "Finish": "완료",
    'Unless otherwise noted, you may just skip any wizard page by clicking "Next" or "Finish".': (
        '별도 안내가 없는 한, "다음" 또는 "완료"를 눌러 마법사 페이지를 건너뛸 수 있습니다.'
    ),

    # Restore Backup Wizard
    "Restore Backup?": "백업 복원",
    "Restore from a backup?": "백업에서 복원하시겠습니까?",
    "\n<p>If you would like to restore OctoPrint configuration from a backup now is the time.</p>\n": (
        "\n<p>기존 OctoPrint 백업 파일에서 설정을 복원하려면 지금 진행할 수 있습니다.</p>\n"
    ),
    (
        "\n<p>\n"
        "    You can always restore from a backup at a later time, but you will first have to run\n"
        "    through the whole wizard in that case.\n"
        "</p>\n"
    ): (
        "\n<p>\n"
        "    나중에 백업에서 복원할 수도 있지만, 그 경우에는 먼저 이 마법사를 끝까지 완료해야 합니다.\n"
        "</p>\n"
    ),
    (
        "\n<p>\n"
        "    You have already proceeded with the wizard beyond the initial restore point. Please finish the wizard first, then restore\n"
        "    afterwards.\n"
        "</p>\n"
    ): (
        "\n<p>\n"
        "    이미 초기 복원 단계를 지나 진행했습니다. 먼저 마법사를 마친 뒤 설정에서 복원해 주세요.\n"
        "</p>\n"
    ),

    # Access Control Wizard
    "Access Control": "접근 제어",
    "Please set up Access Control": "접근 제어를 설정해 주세요",
    'You haven\'t yet set up access control. You need to setup a username and password and click "Create Account" before continuing.': (
        '아직 접근 제어를 설정하지 않았습니다. 계속하려면 사용자 이름과 비밀번호를 입력하고 "계정 만들기"를 눌러 주세요.'
    ),
    (
        "\n<p>\n"
        "    It looks like you haven't configured access control yet, which is now mandatory.\n"
        "    Please <strong>set up a username and password</strong> for the\n"
        "    initial administrator account who will have full access to both the printer and\n"
        "    OctoPrint's settings:\n"
        "</p>\n"
    ): (
        "\n<p>\n"
        "    아직 접근 제어가 설정되어 있지 않습니다(필수 항목).\n"
        "    프린터와 OctoPrint 설정에 대한 전체 권한을 가지는 초기 관리자 계정의\n"
        "    <strong>사용자 이름과 비밀번호를 설정</strong>해 주세요:\n"
        "</p>\n"
    ),
    "Username": "사용자 이름",
    "Invalid username": "올바르지 않은 사용자 이름입니다",
    "Password": "비밀번호",
    "Confirm Password": "비밀번호 확인",
    "Passwords do not match": "비밀번호가 일치하지 않습니다",
    "Create Account": "계정 만들기",

    # Online Connectivity Check Wizard
    "Online Connectivity Check": "인터넷 연결 확인",
    "Configure the connectivity check": "인터넷 연결 확인 설정",
    "Please set up the online connectivity check": "인터넷 연결 확인을 설정해 주세요",
    "You haven't yet decided on whether to enable or disable the online connectivity check. You need to either enable or disable it before continuing.": (
        "인터넷 연결 확인 사용 여부를 아직 선택하지 않았습니다. 계속하려면 활성화 또는 비활성화를 선택해 주세요."
    ),
    (
        "\n    If it is disabled OctoPrint will always assume to have a working connection to the internet.\n"
        "    If that should not actually be the case, server startups, update checks and the like might take longer.\n"
    ): (
        "\n    비활성화하면 OctoPrint는 항상 인터넷에 연결되어 있다고 가정합니다.\n"
        "    실제로 오프라인 상태일 경우 서버 시작이나 업데이트 확인 등에 시간이 더 오래 걸릴 수 있습니다.\n"
    ),
    "\n    OctoPrint comes preconfigured to perform the connectivity check every 15 minutes. You may change the value here.\n": (
        "\n    OctoPrint는 기본적으로 15분마다 인터넷 연결을 확인합니다. 여기에서 주기를 변경할 수 있습니다.\n"
    ),
    (
        "\n    OctoPrint comes preconfigured to utilize Google's DNS server <code>8.8.8.8</code>, port 53 for the connectivity check (if\n"
        "    it's enabled). If you have concerns about using that, define the IP and port of a different online server that you\n"
        "    trust and that has a high availability.\n"
    ): (
        "\n    기본적으로 인터넷 연결 확인에는 Google DNS 서버(<code>8.8.8.8</code>, 포트 53)를 사용합니다.\n"
        "    다른 서버를 원하시면 신뢰할 수 있는 서버의 IP와 포트를 지정할 수 있습니다.\n"
    ),
    (
        "\n    If you also want to check if name resolution works (strongly recommended), define a host name\n"
        "    to check name resolution against. If you don't know what to set here, the default value\n"
        "    (OctoPrint's domain) should work. If you don't want to perform regular resolution checks along\n"
        "    side with the general connectivity check, leave the field empty.\n"
    ): (
        "\n    DNS 이름 확인도 함께 검사하려면(권장) 확인할 호스트 이름을 지정하세요.\n"
        "    잘 모르겠다면 기본값(OctoPrint 도메인)을 그대로 두면 됩니다. 검사하지 않으려면 비워 두세요.\n"
    ),
    (
        "\n    Finally, please decide on whether to enable or disable the connectivity check. You may change the configuration at\n"
        "    any time through Settings > Server right from within OctoPrint.\n"
    ): (
        "\n    마지막으로 인터넷 연결 확인을 활성화할지 비활성화할지 선택해 주세요.\n"
        "    이 설정은 나중에 OctoPrint의 설정 > 서버에서 언제든 변경할 수 있습니다.\n"
    ),
    "Disable Connectivity Check": "연결 확인 비활성화",
    "Enable Connectivity Check": "연결 확인 활성화",
    '\n        Connectivity check is <strong class="text-success">enabled</strong>.\n    ': (
        '\n        인터넷 연결 확인이 <strong class="text-success">활성화</strong>되었습니다.\n    '
    ),
    '\n    Connectivity check is <strong class="text-danger">disabled</strong>.\n': (
        '\n    인터넷 연결 확인이 <strong class="text-danger">비활성화</strong>되었습니다.\n'
    ),

    # Anonymous Usage Tracking Wizard
    "Anonymous Usage Tracking": "익명 사용량 추적",
    "Configure Anonymous Usage Tracking": "익명 사용량 추적 설정",
    "Please set up anonymous usage tracking": "익명 사용량 추적을 설정해 주세요",
    "<strong>Note:</strong> You can always change your decision and also access more granular controls via Settings > Anonymous Usage Tracking.": (
        "<strong>참고:</strong> 설정 > 익명 사용량 추적에서 언제든 선택을 변경하고 세부 항목을 조정할 수 있습니다."
    ),
    "Disable Anonymous Usage Tracking": "익명 사용량 추적 비활성화",
    "Enable Anonymous Usage Tracking": "익명 사용량 추적 활성화",
    '\n        Anonymous Usage Tracking is <strong class="text-success">enabled</strong>.\n    ': (
        '\n        익명 사용량 추적이 <strong class="text-success">활성화</strong>되었습니다.\n    '
    ),
    '\n    Anonymous Usage Tracking is <strong class="text-danger">disabled</strong>.\n': (
        '\n    익명 사용량 추적이 <strong class="text-danger">비활성화</strong>되었습니다.\n'
    ),

    # Plugin Blocklist Wizard
    "Plugin Blocklist": "플러그인 차단 목록",
    "Configure plugin blocklist processing": "플러그인 차단 목록 설정",
    "Please set up the plugin blocklist processing": "플러그인 차단 목록 처리를 설정해 주세요",
    "You haven't yet decided on whether to enable or disable the plugin blocklist processing. You need to either enable or disable it before continuing.": (
        "플러그인 차단 목록 사용 여부를 아직 선택하지 않았습니다. 계속하려면 활성화 또는 비활성화를 선택해 주세요."
    ),
    (
        "\n    To protect against known severe issues with certain versions of third party plugins, OctoPrint supports the use\n"
        "    of a centralized plugin version blocklist to automatically disable such plugin versions before they can interfere with\n"
        "    normal operation, allowing you to uninstall or update them to a newer version.\n"
    ): (
        "\n    심각한 문제가 알려진 서드파티 플러그인 버전으로부터 시스템을 보호하기 위해,\n"
        "    OctoPrint는 중앙 플러그인 차단 목록을 사용하여 문제가 있는 플러그인을 자동으로 비활성화하고\n"
        "    안전하게 삭제하거나 업데이트할 수 있도록 지원합니다.\n"
    ),
    (
        '\n    By default, OctoPrint will use the blocklist hosted at <code>plugins.octoprint.org/blocklist.json</code> which you\n'
        '    can also take a look at in a more human readable format <a href="%(url)s" target="_blank">here</a>.\n'
    ): (
        '\n    기본적으로 OctoPrint는 <code>plugins.octoprint.org/blocklist.json</code>의 차단 목록을 사용하며,\n'
        '    <a href="%(url)s" target="_blank">여기</a>에서 읽기 쉬운 형태로 확인할 수 있습니다.\n'
    ),
    (
        "\n    Please decide whether to allow fetch and use of this centralized blocklist starting with the next server start.\n"
        "    You may also change your decision at any time through Settings > Server right from within OctoPrint.\n"
    ): (
        "\n    다음 서버 시작부터 이 중앙 차단 목록을 가져와 사용할지 선택해 주세요.\n"
        "    나중에 설정 > 서버에서 언제든 변경할 수 있습니다.\n"
    ),
    "Disable Plugin Blocklist Processing": "플러그인 차단 목록 비활성화",
    "Enable Plugin Blocklist Processing": "플러그인 차단 목록 활성화",
    '\n        Plugin blocklist processing is <strong class="text-success">enabled</strong>.\n    ': (
        '\n        플러그인 차단 목록 처리가 <strong class="text-success">활성화</strong>되었습니다.\n    '
    ),
    '\n    Plugin blocklist processing is <strong class="text-danger">disabled</strong>.\n': (
        '\n    플러그인 차단 목록 처리가 <strong class="text-danger">비활성화</strong>되었습니다.\n'
    ),

    # Classic Webcam Wizard
    "Classic Webcam": "클래식 웹캠",
    "Webcam &amp; Timelapse Recordings": "웹캠 및 타임랩스 녹화",
    "\n<p>If you have a webcam, you may now configure it here.</p>\n": (
        "\n<p>웹캠이 있다면 여기에서 설정할 수 있습니다. (Starfish4a는 기본 웹캠 주소가 자동 입력되어 있습니다.)</p>\n"
    ),
    "Webcam": "웹캠",
    (
        "\n<p>\n"
        "    The <strong>Stream URL</strong> is the URL OctoPrint uses to embed the\n"
        "    actual webcam stream (which should be an MJPG stream) into the web\n"
        "    interface. This needs to be reachable <strong>from your browser</strong>.\n"
        "</p>\n"
        "<p>\n"
        "    It may be\n"
        "    <ul>\n"
        "        <li>\n"
        "            a fully qualified URL (<code>http://host:port/path</code>),\n"
        "        </li>\n"
        "        <li>\n"
        "            a URL defaulting to the protocol used for accessing the web\n"
        "            interface (e.g. <code>//host:port/path</code>),\n"
        "        </li>\n"
        "        <li>\n"
        "            an absolute path on the same host as OctoPrint (e.g. <code>/absolute/path</code>) or\n"
        "        </li>\n"
        "        <li>\n"
        "            a relative path on the same host as OctoPrint (e.g. <code>relative/path</code>)\n"
        "        </li>\n"
        "    </ul>\n"
        "</p>\n"
        "<p>\n"
        "    The <strong>Snapshot URL</strong> is the URL OctoPrint uses to fetch single\n"
        "    images from the webcam for creating timelapse recordings. This needs to be\n"
        "    a fully qualified URL reachable <strong>from the OctoPrint server</strong>.\n"
        "</p>\n"
    ): (
        "\n<p>\n"
        "    <strong>스트림 URL(Stream URL)</strong>은 웹 화면에 실시간 웹캠 영상(MJPG 스트림)을\n"
        "    표시할 때 사용하는 주소입니다. <strong>사용자의 브라우저에서 접근</strong>할 수 있어야 합니다.\n"
        "</p>\n"
        "<p>\n"
        "    다음 형식을 사용할 수 있습니다:\n"
        "    <ul>\n"
        "        <li>\n"
        "            전체 URL (<code>http://host:port/path</code>),\n"
        "        </li>\n"
        "        <li>\n"
        "            웹 인터페이스 프로토콜을 따르는 URL (예: <code>//host:port/path</code>),\n"
        "        </li>\n"
        "        <li>\n"
        "            OctoPrint와 같은 호스트의 절대 경로 (예: <code>/absolute/path</code>) 또는\n"
        "        </li>\n"
        "        <li>\n"
        "            OctoPrint와 같은 호스트의 상대 경로 (예: <code>relative/path</code>)\n"
        "        </li>\n"
        "    </ul>\n"
        "</p>\n"
        "<p>\n"
        "    <strong>스냅샷 URL(Snapshot URL)</strong>은 타임랩스 제작을 위해 OctoPrint가\n"
        "    웹캠에서 정지 이미지를 가져올 때 사용하는 주소입니다. <strong>OctoPrint 서버에서 접근</strong>할 수 있는 전체 URL이어야 합니다.\n"
        "</p>\n"
    ),

    # Default Printer Profile Wizard
    "Default Printer Profile": "기본 프린터 프로필",
    "Set up your printer profile": "프린터 프로필 설정",
    (
        "Please make sure the settings below match your printer. If you plan on connecting more than one printer\n"
        "    to OctoPrint, you can also configure additional printer profiles under Settings > Printer Profiles"
    ): (
        "아래 설정이 사용 중인 프린터와 일치하는지 확인하세요. 여러 대의 프린터를 연결할 경우\n"
        "    설정 > 프린터 프로필에서 추가 프로필을 구성할 수 있습니다."
    ),
    "General": "일반",
    "Print bed & build volume": "프린트 베드 및 빌드 크기",
    "Axes": "축(Axes)",
    "Hotend & extruder": "핫엔드 및 익스트루더",

    # Server Commands Wizard
    "Server Commands": "서버 명령",
    (
        "\n<p>\n"
        "    OctoPrint supports calling external commands in order to restart itself or restarting and/or shutting\n"
        "    down the system it is running on. You may configure those here.\n"
        "</p>\n"
    ): (
        "\n<p>\n"
        "    OctoPrint는 서버를 재시작하거나 시스템을 재부팅/종료하기 위해 외부 명령을 실행할 수 있습니다.\n"
        "    여기에서 해당 명령을 설정할 수 있습니다.\n"
        "</p>\n"
    ),
    "OctoPrint related commands": "OctoPrint 관련 명령",
    "System related commands": "시스템 관련 명령",

    # Finish Wizard
    "All Done!": "설정이 완료되었습니다!",
    "\n    Your OctoPrint installation is now all set up and ready to go.\n": (
        "\n    이제 OctoPrint 초기 설정이 모두 완료되어 사용할 준비가 되었습니다.\n"
    ),
    "Please read this for your and your printer's safety!": "사용자와 프린터의 안전을 위해 꼭 읽어 주세요!",
    "Please acknowledge the safety warnings and call for funding": "안전 경고 및 후원 안내를 확인해 주세요",
    "You haven't yet acknowledged all safety warnings and the call for funding. Please do so first.": (
        "아직 모든 안전 경고와 후원 안내에 체크하지 않았습니다. 먼저 확인란을 체크해 주세요."
    ),
    (
        '\n            Even with OctoPrint you should <strong class="text-error">never leave\n'
        "            your printer running unattended</strong>. The electronics in our consumer printers can and\n"
        "            sometimes sadly do catch fire, so stay or have someone else stay close enough to physically intervene\n"
        "            in case of catastrophic failure.\n"
        "        "
    ): (
        '\n            OctoPrint를 사용하더라도 <strong class="text-error">프린터를 무인 상태로\n'
        "            방치해서는 절대 안 됩니다</strong>. 소비자용 3D 프린터의 전자 부품은 드물게 화재 위험이 있으므로,\n"
        "            비상 상황 시 직접 대응할 수 있도록 항상 가까이에서 지켜보시기 바랍니다.\n"
        "        "
    ),
    "I have read and understood this": "내용을 읽고 이해했습니다",
    (
        '\n            You also should <strong class="text-error">never expose OctoPrint on the public internet</strong>,\n'
        "            e.g. through a port forward. It can and <em>will</em> be found, and bad people\n"
        "            <em>will</em> try to abuse it. Don't put yourself at risk, use a safe way to access your instance remotely, like\n"
        '            one of the available <strong><a href="%(url)s" target="_blank" rel="noopener noreferrer">Remote Access plugins!</a></strong>\n'
        "        "
    ): (
        '\n            또한 포트 포워딩 등을 통해 <strong class="text-error">OctoPrint를 공용 인터넷에 직접 노출하지 마세요</strong>.\n'
        "            외부에 노출되면 <em>반드시</em> 탐색되어 악용될 위험이 있습니다. 외부에서 접속해야 한다면\n"
        '            안전한 VPN이나 <strong><a href="%(url)s" target="_blank" rel="noopener noreferrer">원격 접속(Remote Access) 플러그인</a></strong>을 사용하세요.\n'
        "        "
    ),
    "Support OctoPrint's ongoing development!": "OctoPrint의 지속적인 개발을 후원해 주세요!",
    (
        "\n            Work on OctoPrint is only possible through continued financial support by people like you!\n"
        '            If you enjoy OctoPrint, please <strong><a href="%(url)s" target="_blank">click here to learn how to help with its funding</a></strong> -\n'
        "            every bit helps!\n"
        "            <br>\n"
        "            <strong>Thank you!</strong>\n"
        "        "
    ): (
        "\n            OctoPrint 개발은 사용자 여러분의 지속적인 후원 덕분에 이어지고 있습니다!\n"
        '            OctoPrint가 유용하다면 <strong><a href="%(url)s" target="_blank">여기를 눌러 후원 방법을 확인해 주세요</a></strong>.\n'
        "            작은 후원도 큰 힘이 됩니다!\n"
        "            <br>\n"
        "            <strong>감사합니다!</strong>\n"
        "        "
    ),
    "\n    With all that being said, <strong>Happy and Safe Printing</strong>!\n": (
        "\n    그럼 이제 <strong>즐겁고 안전한 3D 출력</strong> 되세요!\n"
    ),

    # Software Update Wizard snippet
    "Software Update": "소프트웨어 업데이트",
    "Update?": "업데이트하시겠습니까?",
    "Update": "업데이트",
    (
        '\n<p>\n'
        '    You are about to set up OctoPrint <span data-bind="text: octoprintData.current"></span>\n'
        '    but <span data-bind="text: octoprintData.available"></span> is available. It is strongly\n'
        '    recommended to update to the latest version before you continue.\n'
        '</p>\n'
    ): (
        '\n<p>\n'
        '    현재 OctoPrint <span data-bind="text: octoprintData.current"></span> 버전을 설정 중이지만,\n'
        '    새 버전 <span data-bind="text: octoprintData.available"></span>을(를) 사용할 수 있습니다.\n'
        '    계속하기 전에 최신 버전으로 업데이트하는 것을 강력히 권장합니다.\n'
        '</p>\n'
    ),

    # =========================================================================
    # 2. Navbar, Login, Footer, Overlays, System Menu
    # =========================================================================
    "Login": "로그인",
    "Log in": "로그인",
    "Logout": "로그아웃",
    "Logout of OctoPrint": "OctoPrint에서 로그아웃",
    "Settings": "설정",
    "User Settings": "사용자 설정",
    "System": "시스템",
    "About": "정보",
    "About OctoPrint": "OctoPrint 정보",
    "Donate": "후원",
    "There is no connection to the internet": "인터넷에 연결되어 있지 않습니다",
    "Please log in": "로그인해 주세요",
    "Please reauthenticate": "다시 인증해 주세요",
    "Incorrect username or password. Hint: Both are case sensitive!": (
        "사용자 이름 또는 비밀번호가 올바르지 않습니다. (대소문자를 구분합니다)"
    ),
    "CSRF protection error. Reloading the page might fix this.": (
        "CSRF 보안 오류가 발생했습니다. 페이지를 새로고침하면 해결될 수 있습니다."
    ),
    "You have made too many failed login attempts. Please try again later.": (
        "로그인 실패 횟수가 너무 많습니다. 잠시 후 다시 시도해 주세요."
    ),
    "Incorrect 2FA credentials.": "2단계 인증 정보가 올바르지 않습니다.",
    "Server is offline": "서버 오프라인",
    "Server is currently offline.": "서버가 현재 오프라인 상태입니다.",
    "Reconnect...": "다시 연결...",
    "Attempt to reconnect": "다시 연결 시도",
    "You need to reauthenticate before you can continue. Please enter your password below.": (
        "계속하려면 다시 인증해야 합니다. 아래에 비밀번호를 입력해 주세요."
    ),
    "The following account is required:": "다음 계정이 필요합니다:",
    "An account with the following permissions is required:": "다음 권한이 있는 계정이 필요합니다:",
    "Forgot password?": "비밀번호를 잊으셨나요?",
    "Remember me": "로그인 상태 유지",
    "You don't seem to have JavaScript enabled": "JavaScript가 활성화되어 있지 않은 것 같습니다",
    "OctoPrint's UI requires JavaScript to work. Please enable JavaScript and reload.": (
        "OctoPrint 웹 화면을 사용하려면 JavaScript가 필요합니다. JavaScript를 켜고 새로고침해 주세요."
    ),
    "Connecting to OctoPrint's server...": "OctoPrint 서버에 연결하는 중...",
    "Loading OctoPrint's UI, please wait...": "OctoPrint 화면을 불러오는 중입니다. 잠시만 기다려 주세요...",
    "Please reload": "새로고침해 주세요",
    "Reload": "새로고침",
    "Reload now": "지금 새로고침",
    "Reloading...": "새로고침 중...",
    "Page reload recommended": "페이지 새로고침 권장",
    "Safe mode is active": "안전 모드가 활성화되어 있습니다",
    (
        "\n                    There is a new version of the server active now, a reload\n"
        "                    of the user interface is needed. This will not interrupt\n"
        "                    any print jobs you might have ongoing. Please reload the\n"
        "                    web interface now by clicking the button below.\n"
        "                "
    ): (
        "\n                    새 버전의 서버가 실행되어 웹 인터페이스를 새로고침해야 합니다.\n"
        "                    진행 중인 출력 작업에는 영향을 주지 않습니다. 아래 버튼을 눌러\n"
        "                    웹 인터페이스를 새로고침해 주세요.\n"
        "                "
    ),
    "Restart OctoPrint": "OctoPrint 재시작",
    "Restart system": "시스템 재부팅",
    "Shutdown system": "시스템 종료",
    "Login successful": "로그인 성공",
    'You are now logged in as "%(username)s"': '"%(username)s"(으)로 로그인되었습니다',
    "Login failed": "로그인 실패",
    "Logout successful": "로그아웃 완료",
    "You are now logged out": "로그아웃되었습니다",
    "Logged in as %(name)s": "%(name)s(으)로 로그인됨",

    # =========================================================================
    # 3. Printer Connection States (connection.py)
    # =========================================================================
    "Detecting": "감지 중",
    "Connecting": "연결 중",
    "Operational": "대기 중 (정상)",
    "Starting": "시작 중",
    "Printing": "출력 중",
    "Pausing": "일시정지 중",
    "Paused": "일시정지됨",
    "Resuming": "재개 중",
    "Cancelling": "취소 중",
    "Finishing": "마무리 중",
    "Offline": "오프라인",
    "Error": "오류",
    "Offline after error": "오류 후 오프라인",
    "Transferring file to printer": "프린터로 파일 전송 중",
    "Detecting serial connection": "시리얼 연결 감지 중",
    "Starting print from SD": "SD 카드 출력 시작 중",
    "Starting to send file to SD": "SD 카드로 파일 전송 시작 중",
    "Printing from SD": "SD 카드에서 출력 중",
    "Sending file to SD": "SD 카드로 파일 전송 중",
    "Transferring file to SD": "SD 카드로 파일 전송 중",
    "Connected": "연결됨",
    "Disconnected": "연결 끊김",

    # =========================================================================
    # 4. Sidebar: Connection, State, Files
    # =========================================================================
    "Connection": "연결",
    "Serial Port": "시리얼 포트",
    "Port": "포트",
    "Baudrate": "통신 속도(Baudrate)",
    "Printer Profile": "프린터 프로필",
    "Connect": "연결",
    "Disconnect": "연결 끊기",
    "Stay Connected": "연결 유지",
    "Set as default connection settings": "기본 연결 설정으로 저장",
    "Auto-connect on server startup": "서버 시작 시 자동 연결",
    "Refresh connection options": "연결 목록 새로고침",
    "No serial port found": "시리얼 포트를 찾을 수 없습니다",

    "State": "상태",
    "Current printer state": "현재 프린터 상태",
    "Error ratio": "오류율",
    "errors": "오류",
    "transmissions": "전송",
    "error ratio": "오류율",
    "File": "파일",
    "Name of file currently selected for printing": "현재 출력용으로 선택된 파일 이름",
    "Uploaded": "업로드 일시",
    "Uploaded by": "업로드한 사용자",
    "Upload date of the file currently selected or printing": "선택되거나 출력 중인 파일의 업로드 일시",
    "User": "사용자",
    "User who selected this file for printing": "이 파일을 출력하도록 선택한 사용자",
    "Current timelapse configuration": "현재 타임랩스 설정",
    "Approx. Total Print Time": "예상 총 출력 시간",
    "Estimated total print time based on analysis of the file or past prints": (
        "파일 분석 또는 과거 출력 기록을 바탕으로 추정한 총 출력 시간"
    ),
    "Thumbnail of print job": "출력 작업 썸네일",
    "Print Time": "경과 시간",
    "Total print time so far": "지금까지 경과한 출력 시간",
    "Print Time Left": "남은 출력 시간",
    "Estimated time until the print job is done. This is only an estimate and accuracy depends heavily on various factors!": (
        "출력 완료까지 남은 예상 시간입니다. 추정치이므로 상황에 따라 차이가 날 수 있습니다."
    ),
    "Printed": "출력 진행량",
    "Bytes printed vs total bytes of file": "전체 파일 크기 대비 출력된 바이트",
    "Print": "출력",
    "Pause": "일시정지",
    "Resume": "재개",
    "Restart": "다시 시작",
    "Cancel": "취소",
    "Cancels the print job": "출력 작업을 취소합니다",
    "Starts the print job": "출력 작업을 시작합니다",
    "Pauses the print job": "출력 작업을 일시정지합니다",
    "Resumes the print job": "출력 작업을 재개합니다",
    "Restarts the print job from the beginning": "출력 작업을 처음부터 다시 시작합니다",
    "This will cancel your print.": "진행 중인 출력이 취소됩니다.",
    "No, continue the print": "아니요, 계속 출력",
    "Yes, cancel the print": "예, 출력 취소",
    "Do you want to start the print job now?": "지금 출력을 시작하시겠습니까?",

    "Files": "파일",
    "Search...": "검색...",
    "Upload": "업로드",
    "Uploading ...": "업로드 중...",
    "Upload (rename)": "업로드 (이름 변경)",
    "Upload (overwrite)": "업로드 (덮어쓰기)",
    "Load": "불러오기",
    "Load and Print": "불러오기 및 출력",
    "Slice": "슬라이스",
    "Download": "다운로드",
    "Download selected": "선택 항목 다운로드",
    "Delete": "삭제",
    "Delete selected": "선택 항목 삭제",
    "Remove": "제거",
    "Move": "이동",
    "Rename": "이름 변경",
    "Move or Rename": "이동 또는 이름 변경",
    "Move or Rename ": "이동 또는 이름 변경 ",
    "Move & Rename": "이동 및 이름 변경",
    "Back": "뒤로",
    "Currently in": "현재 폴더",
    "Free": "여유 공간",
    "Free Space: %(freespace)s": "여유 공간: %(freespace)s",
    "File Size: %(filesize)s": "파일 크기: %(filesize)s",
    "Size": "크기",
    "Size:": "크기:",
    "Size: %(size)s": "크기: %(size)s",
    "Date": "날짜",
    "Name": "이름",
    "Details": "상세 정보",
    "Action": "동작",
    "Additional data": "추가 정보",
    "Internal": "내부 이름",
    "Updated": "수정 일시",
    "Last printed": "마지막 출력",
    "Last print time": "마지막 출력 시간",
    "Create folder...": "새 폴더 만들기...",
    "Create Folder": "폴더 만들기",
    "Create a new folder": "새 폴더 만들기",
    "Folder name": "폴더 이름",
    "Create": "만들기",
    "Hint: You can also drag and drop files on this page to upload them to the currently selected storage (if upload is supported).": (
        "팁: 이 페이지로 파일을 드래그 앤 드롭하여 현재 선택된 저장소에 업로드할 수도 있습니다."
    ),
    "File list settings": "파일 목록 설정",
    "Apply filters to search results": "검색 결과에 필터 적용",
    "Sort by name": "이름순 정렬",
    "Sort by upload date": "업로드 날짜순 정렬",
    "Sort by file size": "파일 크기순 정렬",
    "Sort by date of last print": "마지막 출력일순 정렬",
    "Sort by date": "날짜순 정렬",
    "Sort by Folders, Files": "폴더 먼저, 파일 나중",
    "Sort by Files, Folders": "파일 먼저, 폴더 나중",
    "Mixed": "혼합",
    "ascending": "오름차순",
    "descending": "내림차순",
    "Hide successfully printed files": "출력 완료된 파일 숨기기",
    "Only show model files": "모델 파일만 표시",
    "Only show machine code files": "G-Code 파일만 표시",
    "Only show %(type)s files": "%(type)s 파일만 표시",
    "Refresh thumbnails of current folder": "현재 폴더 썸네일 새로고침",
    "Refresh thumbnails of current folder (recursively)": "현재 폴더 및 하위 폴더 썸네일 새로고침",
    "Refresh file list": "파일 목록 새로고침",
    "Refreshing list ...": "목록 새로고침 중...",
    "Printer Storage operations": "프린터 저장소(SD) 작업",
    "Initialize printer storage": "프린터 저장소(SD) 초기화",
    "Release printer storage": "프린터 저장소(SD) 해제",
    "Select all on this page": "이 페이지 전체 선택",
    "Select all": "전체 선택",
    "Clear selection": "선택 해제",
    "%(count)d selected": "%(count)d개 선택됨",
    "File already exists": "파일이 이미 존재합니다",
    "File already exists: %(name)s": "파일이 이미 존재합니다: %(name)s",
    "Existing file": "기존 파일",
    "New file": "새 파일",
    "Rename to": "새 이름",
    "Select destination folder": "대상 폴더 선택",
    'You are about to delete "%(file)s" forever.': '"%(file)s" 파일을 영구적으로 삭제합니다.',

    # =========================================================================
    # 5. Tabs: Temperature, Control, GCode Viewer, Terminal, Timelapse
    # =========================================================================
    # Temperature Tab
    "Temperature": "온도",
    "Temperatures": "온도",
    "Actual": "현재 온도",
    "Target": "목표 온도",
    "Offset": "오프셋",
    "Off": "끄기",
    "off": "꺼짐",
    "Set": "설정",
    "Hotend": "핫엔드",
    "Bed": "베드",
    "Chamber": "챔버",
    "Tool": "도구(노즐)",
    "Extruder": "익스트루더",
    "Show state marks": "상태 표시선 보기",
    "Show non-stock state marks": "사용자 정의 상태 표시선 보기",
    "Current actual temperature as reported by your printer": "프린터에서 보고된 현재 실제 온도",
    "Current target temperature as reported by your printer": "프린터에 설정된 목표 온도",
    "Set temperature profile": "온도 프리셋 설정",
    "Offset to apply to temperature commands sent from files": "파일에서 전송되는 온도 명령에 적용할 오프셋",
    "Fine adjust: -1°C": "미세 조정: -1°C",
    "Fine adjust: +1°C": "미세 조정: +1°C",
    "Change Offset": "오프셋 변경",
    "Delete Offset": "오프셋 삭제",
    "Changing Offset of %(name)s": "%(name)s 오프셋 변경",
    "Set %(name)s (%(value)s)": "%(name)s 설정 (%(value)s)",

    # Control Tab
    "Control": "제어",
    "Refresh webcam view": "웹캠 화면 새로고침",
    "Keyboard controls active": "키보드 제어 활성화됨",
    "X Axis": "X축",
    "Y Axis": "Y축",
    "Z Axis": "Z축",
    "Home X/Y": "X/Y 원점(Home)",
    "Home Z": "Z 원점(Home)",
    "Home": "원점(Home)",
    "Stepsize": "이동 단위",
    "Hint: If you move your mouse over the picture, you enter keyboard control mode.": (
        "팁: 영상 위에 마우스를 올리면 키보드로 프린터를 제어할 수 있습니다."
    ),
    "Move front": "앞으로 이동",
    "Move back": "뒤로 이동",
    "Move left": "왼쪽으로 이동",
    "Move right": "오른쪽으로 이동",
    "Move up": "위로 이동",
    "Move down": "아래로 이동",
    "Feed rate modifier:": "이송 속도 배율:",
    "Flow rate modifier:": "유량(Flow) 배율:",
    "Please note!": "참고하세요!",
    "The feed rate can only be set, it cannot be read back from the firmware due to a limitation of the communication protocol. There is no way to show the current setting.": (
        "통신 프로토콜 특성상 이송 속도는 설정만 가능하며 펌웨어에서 현재 값을 읽어올 수 없습니다."
    ),
    "The flow rate can only be set, it cannot be read back from the firmware due to a limitation of the communication protocol. There is no way to show the current setting.": (
        "통신 프로토콜 특성상 유량은 설정만 가능하며 펌웨어에서 현재 값을 읽어올 수 없습니다."
    ),
    "The selected tool can only be set, it cannot be read back from the firmware due to a limitation of the communication protocol. There is no way to show the current setting.": (
        "통신 프로토콜 특성상 선택된 도구는 설정만 가능하며 펌웨어에서 현재 값을 읽어올 수 없습니다."
    ),
    "Extrude": "압출(Extrude)",
    "Retract": "후퇴(Retract)",
    "Switch Tool...": "도구 전환...",
    "Motors off": "모터 끄기",
    "Fan on": "팬 켜기",
    "Fan off": "팬 끄기",

    # GCode Viewer Tab
    "GCode Viewer": "GCode 뷰어",
    "Parsing...": "분석 중...",
    "Analyzing...": "해석 중...",
    "Ready!": "준비 완료!",
    "Model size": "모델 크기",
    "Estimated layer height": "예상 레이어 높이",
    "Estimated total print time": "예상 총 출력 시간",
    "Estimated print time": "예상 출력 시간",
    "Layers with extrusion": "압출이 있는 레이어 수",
    "Layer number": "레이어 번호",
    "Layer height": "레이어 높이",
    "GCODE commands": "GCODE 명령 수",
    "Filament": "필라멘트",
    "Previous layer": "이전 레이어",
    "Next layer": "다음 레이어",
    "Model info": "모델 정보",
    "Layer info": "레이어 정보",
    "Renderer options": "렌더러 옵션",
    "Sync with job progress": "출력 진행 상황과 동기화",
    "Center viewport on model": "모델 중앙 정렬",
    "Zoom in on model": "모델 확대",
    "Show moves": "이동 경로 표시",
    "Show retracts": "리트랙트 표시",
    "Show approx. print head position": "예상 프린트 헤드 위치 표시",
    "Also show previous layer": "이전 레이어 함께 표시",
    "Also show current layer": "현재 레이어 함께 표시",
    "Also show next layer": "다음 레이어 함께 표시",
    "Reset viewport": "화면 초기화",
    "Hide empty layers": "빈 레이어 숨기기",
    "Reset options": "옵션 초기화",
    "Force compression": "강제 압축 사용",
    "Yes, please visualize %(name)s regardless of its size": "예, 크기와 상관없이 %(name)s 시각화",

    # Terminal Tab
    "Terminal": "터미널",
    "Send": "전송",
    "Autoscroll": "자동 스크롤",
    "Scroll to end": "맨 아래로 이동",
    "Copy all": "전체 복사",
    "Clear log window": "로그 창 지우기",
    "Clear all": "모두 지우기",
    "For performance reasons only a limited amount of terminal functionality is enabled right now.": (
        "성능 보호를 위해 현재 일부 터미널 기능만 활성화되어 있습니다."
    ),
    "Fake Acknowledgement": "가짜 응답(Fake OK) 전송",
    "Force fancy functionality": "고급 터미널 기능 강제 활성화",
    "Force terminal output during printing": "출력 중 터미널 출력 강제 표시",
    "showing %(displayed)d lines (buffer full)": "%(displayed)d줄 표시 중 (버퍼 가득 참)",
    "showing %(displayed)d lines": "%(displayed)d줄 표시 중",

    # Timelapse Tab
    "Timelapse": "타임랩스",
    "Timelapse Configuration": "타임랩스 설정",
    "Timelapse Mode": "타임랩스 모드",
    "On Z Change": "Z축 변경 시 촬영",
    "Timed": "일정 시간마다 촬영",
    "Note": "참고",
    "Note: ": "참고: ",
    "Take note that timelapse configuration is disabled while your printer is printing.": (
        "프린터가 출력 중일 때는 타임랩스 설정을 변경할 수 없습니다."
    ),
    'Does not work when printing from the printer\'s SD Card (no way to detect the change in Z reliably). Use "Timed" mode for those prints instead.': (
        '프린터 SD 카드에서 출력할 때는 Z축 변화를 정확히 감지할 수 없어 동작하지 않습니다. 대신 "일정 시간마다 촬영(Timed)" 모드를 사용하세요.'
    ),
    "Minimum interval": "최소 촬영 간격",
    "OctoPrint will rate limit snapshots to this minimum interval. This is to prevent against performance issues with vase mode/continuous z prints.": (
        "스냅샷 촬영 최소 간격을 제한하여 화병 모드(Vase mode) 등 연속 Z 이동 시 성능 저하를 방지합니다."
    ),
    "Snapshot interval": "스냅샷 촬영 간격",
    "Timelapse frame rate": "타임랩스 프레임 속도",
    "Timelapse post roll": "타임랩스 종료 정지 화면",
    "OctoPrint will use the final picture to add this many seconds to the end of your rendered timelapse.": (
        "완성된 타임랩스 영상 끝에 마지막 사진을 지정한 초만큼 추가로 유지합니다."
    ),
    "Retraction Z-Hop": "리트랙션 Z-Hop",
    "Render timelapse after print": "출력 완료 후 타임랩스 렌더링",
    "On success": "출력 성공 시",
    "On failure": "출력 실패 시",
    "Save as default": "기본값으로 저장",
    "Check this to make your selected timelapse mode and options persist across restarts.": (
        "선택한 타임랩스 모드와 옵션을 재시작 후에도 기본값으로 유지합니다."
    ),
    "You have unsaved changes. Don't forget to save them.": (
        "저장하지 않은 변경 사항이 있습니다. 저장 버튼을 눌러 주세요."
    ),
    "Save changes": "변경 사항 저장",
    "Reset to active configuration": "현재 적용된 설정으로 되돌리기",
    "Timelapse not fully configured": "타임랩스 설정이 완료되지 않았습니다",
    "Currently configured snapshot (from default webcam)": "현재 설정된 스냅샷 (기본 웹캠)",
    "Snapshots supported by default webcam": "기본 웹캠에서 스냅샷 지원됨",
    "Currently configured default webcam cannot take snapshots": "현재 기본 웹캠은 스냅샷을 지원하지 않습니다",
    "Path to FFMPEG is configured": "FFMPEG 경로가 설정되어 있습니다",
    "Path to FFMPEG is not configured": "FFMPEG 경로가 설정되어 있지 않습니다",
    "Timelapse Render Progress": "타임랩스 렌더링 진행률",
    "Finished Timelapses": "완성된 타임랩스",
    "Recorded:": "녹화 일시:",
    "Unrendered Timelapses": "렌더링되지 않은 타임랩스",
    "Frames": "프레임",
    "Delete unrendered timelapse": "미렌더링 타임랩스 삭제",
    "Render timelapse": "타임랩스 렌더링",
    "Rendering timelapse": "타임랩스 렌더링 중",
    "Cannot render timelapse": "타임랩스를 렌더링할 수 없습니다",
    "Rendering timelapse failed": "타임랩스 렌더링 실패",
    "Timelapse ready": "타임랩스 완성됨",
    "Rendering %(target)s...": "%(target)s 렌더링 중...",
    "Rendering %(target)s... (%(progress)d%%)": "%(target)s 렌더링 중... (%(progress)d%%)",
    "Capturing timelapse postroll": "타임랩스 종료 정지 화면 캡처 중",
    "Could not capture snapshots": "스냅샷을 캡처할 수 없습니다",
    "Could not remove timelapse": "타임랩스를 삭제할 수 없습니다",
    "Deleting timelapse files": "타임랩스 파일 삭제 중",
    "Deleting %(count)d timelapse files...": "타임랩스 파일 %(count)d개 삭제 중...",

    # =========================================================================
    # 6. Settings Dialog, Common Controls, Plugins & JS Labels
    # =========================================================================
    "OctoPrint Settings": "OctoPrint 설정",
    "Printer": "프린터",
    "Printer Connection": "프린터 연결",
    "Serial Connection": "시리얼 연결",
    "Printer Profiles": "프린터 프로필",
    "Terminal Filters": "터미널 필터",
    "GCODE Scripts": "GCODE 스크립트",
    "Features": "기능",
    "Webcam & Timelapse": "웹캠 및 타임랩스",
    "Folders": "폴더",
    "API": "API",
    "Appearance": "모양(언어/테마)",
    "Server": "서버",
    "Access": "접근",
    "Interface": "인터페이스",
    "Plugins": "플러그인",
    "Plugin Manager": "플러그인 관리자",
    "Backup & Restore": "백업 및 복원",
    "System Information": "시스템 정보",
    "System info": "시스템 정보",
    "Download Systeminfo Bundle": "시스템 정보 번들 다운로드",
    "The snappy web interface for your 3D printer": "3D 프린터를 위한 빠르고 편리한 웹 인터페이스",

    # Appearance & Language Packs
    "Language": "언어",
    "Default Language": "기본 언어",
    "Language Packs": "언어팩",
    "Manage...": "관리...",
    "Manage Language Packs...": "언어팩 관리...",
    "Available Language Packs": "설치된 언어팩",
    "Last update:": "마지막 업데이트:",
    "No additional Language Packs are installed at the moment.": "현재 추가로 설치된 언어팩이 없습니다.",
    "Upload additional Language Packs": "언어팩 추가 업로드",
    "Autodetect from browser": "브라우저 언어 자동 감지",
    "Site default": "사이트 기본값",
    "Changes to the interface language will only become active after a reload of the page.": (
        "언어 변경 사항은 페이지를 새로고침한 후 적용됩니다."
    ),
    "Changes to the default interface language will only become active after a reload of the page and only be active if not overridden by the users language settings.": (
        "기본 인터페이스 언어 변경 사항은 페이지를 새로고침한 후 적용되며, 개별 사용자 언어 설정이 없을 때만 사용됩니다."
    ),
    "Please note that you will have to reload the page in order for any newly added language packs to become available.": (
        "새로 추가한 언어팩을 사용하려면 페이지를 새로고침해야 합니다."
    ),
    "Color": "색상",
    "Transparent color": "투명 색상",
    "Show temperatures in Fahrenheit as well as Celsius": "섭씨(°C)와 함께 화씨(°F) 온도도 표시",
    "Show fuzzy print time estimates": "대략적인 남은 출력 시간으로 표시",
    "Close dialogs by clicking outside": "대화상자 바깥을 클릭하면 닫기",
    "Show internal filename in the files sidebar (if available)": "파일 목록에 내부 파일명 함께 표시",
    "Thumbnails": "썸네일",
    "File list": "파일 목록",
    "State panel": "상태 패널",
    "Display thumbnails in the file list, if available": "파일 목록에 썸네일 표시",
    "Display thumbnails in the state panel, if available": "상태 패널에 썸네일 표시",

    # Features & Folders & Webcam Settings
    "Enable Temperature Graph": "온도 그래프 사용",
    "Enable model size detection and warn if model exceeds print bed": "모델 크기 감지 및 베드 초과 경고 사용",
    "Remember selected folder in file list": "파일 목록에서 마지막 선택 폴더 기억",
    "Confirm before starting a print": "출력 시작 전 확인 대화상자 표시",
    "Confirm before cancelling a print": "출력 취소 전 확인 대화상자 표시",
    "Confirm before overwriting a file by upload": "업로드로 파일 덮어쓰기 전 확인",
    "Confirm before deleting a file": "파일 삭제 전 확인 대화상자 표시",
    "Enable drag and drop upload overlay": "드래그 앤 드롭 업로드 오버레이 사용",
    "Enable SD support": "SD 카드 지원 사용",
    "Enable Keyboard Control": "키보드 제어 사용",
    "Upload Folder": "업로드 폴더",
    "Timelapse Folder": "타임랩스 폴더",
    "Watched Folder": "감시 폴더",
    "Disk space thresholds": "디스크 공간 경고 기준",
    "Webcam Streaming": "웹캠 스트리밍",
    "Timelapse Recordings": "타임랩스 녹화",
    "Snapshot URL": "스냅샷 URL",
    "Snapshot Webcam": "스냅샷 웹캠",
    "Fallback Webcam": "대체 웹캠",
    "Enable timelapse support": "타임랩스 지원 사용",
    "Enable webcam support": "웹캠 지원 사용",
    "Enable OctoPrint watermark in timelapse movies": "타임랩스 영상에 OctoPrint 워터마크 표시",
    "Path to FFMPEG": "FFMPEG 경로",
    "Timelapse bitrate": "타임랩스 비트레이트",
    "Video codec": "비디오 코덱",
    "FFMPEG threads": "FFMPEG 스레드 수",
    "FFMPEG command line": "FFMPEG 명령줄",
    "Stream test": "스트림 테스트",
    "Snapshot test": "스냅샷 테스트",
    "Snapshot test failed": "스냅샷 테스트 실패",

    # Server / Connectivity / Blocklist Settings
    "Connectivity check": "인터넷 연결 확인",
    "Enable regular connectivity check": "정기적인 인터넷 연결 확인 사용",
    "Check interval": "확인 간격",
    "Host IP": "호스트 IP",
    "Hostname": "호스트 이름",
    "Test host & port": "호스트 및 포트 테스트",
    "Test name resolution": "DNS 이름 확인 테스트",
    "The server is reachable": "서버에 연결할 수 있습니다",
    "The server is not reachable": "서버에 연결할 수 없습니다",
    "Name can be resolved": "도메인 이름을 확인할 수 있습니다",
    "Name cannot be resolved": "도메인 이름을 확인할 수 없습니다",
    "Plugin blocklist processing": "플러그인 차단 목록 처리",
    "Enable plugin blocklist processing on startup": "시작 시 플러그인 차단 목록 처리 사용",
    "Security related settings": "보안 관련 설정",
    "Debug options": "디버그 옵션",
    "Command to restart the OctoPrint server": "OctoPrint 서버 재시작 명령",
    "Command to restart the system OctoPrint is running on": "시스템 재부팅 명령",
    "Command to shut down the system OctoPrint is running on": "시스템 종료 명령",
    "Needs restart": "재시작 필요",
    "Needs a restart of OctoPrint to become active.": "적용하려면 OctoPrint를 재시작해야 합니다.",

    # Access Control / User Settings / Printer Profiles
    "Users": "사용자",
    "Groups": "그룹",
    "Add user": "사용자 추가",
    'Edit user "%(name)s"': '사용자 "%(name)s" 편집',
    "Delete user": "사용자 삭제",
    "Add group": "그룹 추가",
    'Edit group "%(name)s"': '그룹 "%(name)s" 편집',
    "Current Password": "현재 비밀번호",
    "New Password": "새 비밀번호",
    "Repeat Password": "새 비밀번호 확인",
    "API Key": "API 키",
    "Current API Key": "현재 API 키",
    "Global API Key": "전역 API 키",
    "Reveal API Key": "API 키 보기",
    "QR Code": "QR 코드",
    "Add Profile...": "프로필 추가...",
    "Add Printer Profile": "프린터 프로필 추가",
    'Edit Printer Profile "%(name)s"': '프린터 프로필 "%(name)s" 편집',
    "Default Connection Settings": "기본 연결 설정",
    "Connection Parameters": "연결 매개변수",
    "Attempt to autoconnect on startup with these settings": "시작 시 이 설정으로 자동 연결 시도",

    # Software Update & Plugin Manager & Backup
    "Update available": "업데이트 가능",
    "Update Available": "업데이트 가능",
    "Up-to-date": "최신 버전입니다",
    "Everything is up-to-date": "모든 항목이 최신 버전입니다",
    "Update now": "지금 업데이트",
    "Updating...": "업데이트 중...",
    "Updating, please wait.": "업데이트 중입니다. 잠시만 기다려 주세요.",
    "Now updating, please wait.": "업데이트를 진행 중입니다. 잠시만 기다려 주세요.",
    "Now updating %(name)s to %(version)s": "%(name)s을(를) %(version)s 버전으로 업데이트 중",
    "Release Notes": "릴리스 노트",
    "Update successful, restarting!": "업데이트 성공, 재시작하는 중!",
    "Update successful, restart required!": "업데이트 성공, 재시작이 필요합니다!",
    "Update successful!": "업데이트 완료!",
    "The update finished successfully.": "업데이트가 성공적으로 완료되었습니다.",
    "Update failed!": "업데이트 실패!",
    "Restart failed": "재시작 실패",
    "No internet connection": "인터넷 연결 없음",
    "Update not possible": "업데이트할 수 없음",
    "Are you sure you want to proceed?": "정말 진행하시겠습니까?",
    "Are you sure you want to update now?": "지금 업데이트하시겠습니까?",
    "Install": "설치",
    "Reinstall": "재설치",
    "Uninstall": "제거",
    "Uninstall & clean up data": "제거 및 데이터 정리",
    "Installing plugin...": "플러그인 설치 중...",
    "Installing plugins...": "플러그인 설치 중...",
    "Uninstalling plugin...": "플러그인 제거 중...",
    "Enable Plugin": "플러그인 활성화",
    "Disable Plugin": "플러그인 비활성화",
    "Disable plugin": "플러그인 비활성화",
    "Disabled": "비활성화됨",
    "Incompatible": "호환되지 않음",
    "Blocklisted": "차단됨",
    "Restart now": "지금 재시작",
    "Restart in progress": "재시작 진행 중",
    "Creating backup...": "백업 생성 중...",
    "Backup created successfully": "백업이 성공적으로 생성되었습니다",
    "Creating the backup failed": "백업 생성에 실패했습니다",
    "Restoring from backup...": "백업에서 복원 중...",
    "Restore successful!": "복원 완료!",
    "Restore failed!": "복원 실패!",

    # Common Buttons, Status, Units, Misc
    "Save": "저장",
    "Saving ...": "저장 중...",
    "Close": "닫기",
    "Confirm": "확인",
    "Continue": "계속",
    "Proceed": "진행",
    "Abort": "중단",
    "Done": "완료",
    "Done!": "완료!",
    "Yes": "예",
    "No": "아니요",
    "Enable": "활성화",
    "Allow": "허용",
    "Deny": "거부",
    "Ignore": "무시",
    "Later": "나중에",
    "Test": "테스트",
    "Browse...": "찾아보기...",
    "Preview": "미리보기",
    "Always": "항상",
    "Never": "사용 안 함",
    "Advanced options": "고급 옵션",
    "Warning": "경고",
    "Critical": "심각",
    "Unknown": "알 수 없음",
    "unknown": "알 수 없음",
    "Total": "합계",
    "Progress": "진행률",
    "Are you sure?": "정말 진행하시겠습니까?",
    "Got it!": "확인했습니다!",
    "Supported": "지원됨",
    "Not supported": "지원되지 않음",
    "Error!": "오류!",
    "Something went wrong": "문제가 발생했습니다",
    "Operation failed": "작업에 실패했습니다",
    "Error reported by printer": "프린터에서 오류 보고됨",
    "Communication error": "통신 오류",
    "Error connecting to printer": "프린터 연결 오류",
    "Error starting a print": "출력 시작 오류",
    "Could not autodetect your printer": "프린터를 자동으로 감지할 수 없습니다",
    "Unknown error": "알 수 없는 오류",
    "Printer reset detected": "프린터 재설정이 감지되었습니다",
    "Settings update detected": "서버 설정 변경 감지됨",
    "Reload all": "모두 새로고침",
    "Reload only non-conflicting changes": "충돌하지 않는 변경 사항만 새로고침",
    "Enter value": "값 입력",
    "Please enter a new value:": "새 값을 입력해 주세요:",
    "sec": "초",
    "min": "분",
    "now": "지금",
    "a few seconds": "몇 초",
    "less than a minute": "1분 미만",
    "a minute": "1분",
    "2 minutes": "2분",
    "%(minutes)d minutes": "%(minutes)d분",
    "%(minutes)d min": "%(minutes)d분",
    "%(seconds)d sec": "%(seconds)d초",
    "40 minutes": "40분",
    "50 minutes": "50분",
    "1 hour": "1시간",
    "%(hours)d hour": "%(hours)d시간",
    "%(hours)d hours": "%(hours)d시간",
    "%(hours)d.5 hours": "%(hours)d.5시간",
    "1 day": "1일",
    "%(days)d day": "%(days)d일",
    "%(days)d days": "%(days)d일",
    "%(days)d.5 days": "%(days)d.5일",
    "default": "기본값",
    "red": "빨강",
    "orange": "주황",
    "yellow": "노랑",
    "green": "초록",
    "blue": "파랑",
    "violet": "보라",
    "black": "검정",
    "white": "흰색",
    "left": "왼쪽",
    "right": "오른쪽",
    "center": "가운데",
    "Center": "가운데",
    "Lower Left": "좌측 하단",
    "No prints yet": "아직 출력 기록이 없습니다",
    "Achievements": "업적",
    "Achievement unlocked!": "업적 달성!",
    "Printer Notification": "프린터 알림",
    "Message from your printer": "프린터 메시지",
    "Access Request": "접근 요청",
    "Your OctoPrint version is outdated.": "OctoPrint 버전이 오래되었습니다.",
    "You should update as soon as possible.": "가능한 한 빨리 업데이트해 주세요.",
    "Outdated OctoPrint": "구버전 OctoPrint",
    "Storage starting to run out": "저장 공간이 부족해지고 있습니다",
    "Storage close to running out": "저장 공간이 거의 가득 찼습니다",
    "folder": "폴더",
    "file": "파일",
    "width": "가로",
    "depth": "세로",
    "height": "높이",
    "Object": "오브젝트",
    "Travel": "이동",
    "Deleting": "삭제 중",
    "Copying": "복사 중",
    "Moving": "이동 중",
    "Graph": "그래프",
    "Presets": "프리셋",
    "Connection Type": "연결 유형",
}


PLACEHOLDER_RE = re.compile(r"%\([^)]+\)[#0\- +]?(?:\d+|\*)?(?:\.\d+)?[hlL]?[diouxXeEfFgGcrs]|%%|\{[a-zA-Z0-9_]+\}")
DATABIND_RE = re.compile(r'data-bind="[^"]+"')


def validate_translations(pot_json_path: str | None = None) -> None:
    pot_ids = None
    if pot_json_path and os.path.isfile(pot_json_path):
        import json
        with open(pot_json_path, "r", encoding="utf-8") as f:
            pot_ids = {e["msgid"] for e in json.load(f)}

    errors = []
    for msgid, msgstr in TRANSLATIONS.items():
        if not msgstr:
            errors.append(f"Empty translation for: {msgid!r}")
        if pot_ids is not None and msgid not in pot_ids:
            errors.append(f"msgid not found in OctoPrint 2.0.3 messages.pot: {msgid!r}")

        src_ph = sorted(PLACEHOLDER_RE.findall(msgid))
        dst_ph = sorted(PLACEHOLDER_RE.findall(msgstr))
        if src_ph != dst_ph:
            errors.append(f"Placeholder mismatch for {msgid!r}: expected {src_ph}, got {dst_ph}")

        src_db = sorted(DATABIND_RE.findall(msgid))
        dst_db = sorted(DATABIND_RE.findall(msgstr))
        if src_db != dst_db:
            errors.append(f"data-bind mismatch for {msgid!r}: expected {src_db}, got {dst_db}")

    if errors:
        for err in errors:
            print("ERROR:", err, file=sys.stderr)
        sys.exit(1)


def compile_mo(catalog: dict[str, str]) -> bytes:
    """Compile a msgid -> msgstr dict (including '' header) into GNU gettext .mo bytes."""
    keys = sorted(catalog.keys())
    offsets = []
    ids_blob = bytearray()
    strs_blob = bytearray()

    for k in keys:
        k_bytes = k.encode("utf-8")
        v_bytes = catalog[k].encode("utf-8")
        offsets.append((len(ids_blob), len(k_bytes), len(strs_blob), len(v_bytes)))
        ids_blob.extend(k_bytes + b"\x00")
        strs_blob.extend(v_bytes + b"\x00")

    keystart = 7 * 4 + 16 * len(keys)
    valuestart = keystart + len(ids_blob)

    koffsets = []
    voffsets = []
    for o1, l1, o2, l2 in offsets:
        koffsets.extend([l1, o1 + keystart])
        voffsets.extend([l2, o2 + valuestart])

    header = struct.pack(
        "<Iiiiiii",
        0x950412DE,          # GNU gettext little-endian magic
        0,                   # format revision 0
        len(keys),           # number of strings
        7 * 4,               # offset of original string table
        7 * 4 + len(keys) * 8,  # offset of translation string table
        0,                   # size of hashing table
        0,                   # offset of hashing table
    )
    k_arr = array.array("I", koffsets)
    v_arr = array.array("I", voffsets)
    if sys.byteorder != "little":
        k_arr.byteswap()
        v_arr.byteswap()

    return header + k_arr.tobytes() + v_arr.tobytes() + bytes(ids_blob) + bytes(strs_blob)


def po_escape(s: str) -> str:
    return (
        s.replace("\\", "\\\\")
        .replace('"', '\\"')
        .replace("\t", "\\t")
        .replace("\r", "\\r")
    )


def format_po_string(keyword: str, s: str) -> str:
    if "\n" not in s:
        return f'{keyword} "{po_escape(s)}"\n'
    lines = [f'{keyword} ""\n']
    parts = s.split("\n")
    for idx, part in enumerate(parts):
        suffix = "\\n" if idx < len(parts) - 1 else ""
        if part or suffix:
            lines.append(f'"{po_escape(part)}{suffix}"\n')
    return "".join(lines)


def write_po(path: str, catalog: dict[str, str]) -> None:
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write("# Korean (ko) translation pack for OctoPrint 2.x bundled with Starfish4a\n")
        f.write("# License: AGPL-3.0\n\n")
        f.write('msgid ""\n')
        f.write(format_po_string("msgstr", catalog[""]))
        f.write("\n")
        for k in sorted(k for k in catalog if k != ""):
            f.write(format_po_string("msgid", k))
            f.write(format_po_string("msgstr", catalog[k]))
            f.write("\n")


def main() -> None:
    pot_json = sys.argv[1] if len(sys.argv) > 1 else None
    validate_translations(pot_json)

    catalog = {"": HEADER}
    catalog.update(TRANSLATIONS)

    mo_bytes = compile_mo(catalog)

    # Verify with Python's built-in GNUTranslations parser
    parsed = gettext.GNUTranslations(io.BytesIO(mo_bytes))
    assert parsed.gettext("Setup Wizard") == "설정 마법사"
    assert parsed.gettext("Operational") == "대기 중 (정상)"
    assert parsed.gettext("Create Account") == "계정 만들기"
    assert parsed.gettext("Timelapse Configuration") == "타임랩스 설정"
    for k, v in TRANSLATIONS.items():
        got = parsed.gettext(k)
        assert got == v, f"Roundtrip mismatch for {k!r}: got {got!r}, expected {v!r}"

    os.makedirs(os.path.dirname(OUT_MO_PATH), exist_ok=True)
    with open(OUT_MO_PATH, "wb") as f:
        f.write(mo_bytes)

    with open(OUT_META_PATH, "w", encoding="utf-8", newline="\n") as f:
        f.write('author: "Starfish4a"\n')
        f.write("last_update: 2026-12-27 00:00:00\n")

    write_po(OUT_PO_PATH, catalog)

    print(
        f"SUCCESS: Compiled {len(TRANSLATIONS)} Korean translations -> "
        f"{OUT_MO_PATH} ({len(mo_bytes)} bytes)"
    )


if __name__ == "__main__":
    main()
