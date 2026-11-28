package com.jwahn.englishspeaking.data.db

/**
 * 분야별 학습 (자체 제작): 여행 · 비즈니스 · 회의 · 자동차 엔지니어링 · CAE 엔지니어링 · 조선·해양 · 제조·품질.
 * 분야마다 전문 단어(단어장 챕터), 쉐도잉·듣기용 현장 문장, 핵심 패턴, AI 롤플레이 시나리오가 있다.
 * 단어 형식: 단어|발음기호|뜻|예문|예문 해석|이모지
 */
object FieldContent {

    data class Field(
        val id: String,
        val emoji: String,
        val label: String,
        val desc: String,
        /** AI에게 문장을 더 만들어 달라고 할 때 쓰는 영어 주제 */
        val topicEn: String,
        /** 첫 실행에서 고르는 목표 (이 목표면 이 분야를 먼저 보여 준다) */
        val goal: String,
        private val rows: String,
        val sentences: List<Pair<String, String>>,
        val patterns: List<Seed.SeedPattern>,
        val scenarios: List<ScenarioEntity>,
        /** 단어장 챕터 이름 (기존 챕터와 겹치지 않게) */
        val chapterTitle: String = label,
    ) {
        /** 단어장 챕터 출처 표시 */
        val source: String get() = "field:$id"
        /** AI 튜터 카테고리 (= id) */
        val tutorCategory: String get() = id
        /** 패턴 카테고리 (패턴 드릴 분야별 필터) */
        val patternCategory: String get() = label

        fun chapter(): Pair<ChapterEntity, List<WordEntity>> =
            ChapterEntity(title = chapterTitle, description = desc, source = source, level = 2, emoji = emoji) to words()

        fun words(): List<WordEntity> = rows.trim().lines().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
            val p = line.split("|")
            WordEntity(
                chapterId = 0, text = p[0], ipa = p[1], meaningKo = p[2],
                exampleEn = p.getOrElse(3) { "" }, exampleKo = p.getOrElse(4) { "" }, emoji = p.getOrElse(5) { "" },
            )
        }
    }

    private fun scenario(category: String, title: String, emoji: String, persona: String, goal: String, missions: String) =
        ScenarioEntity(category = category, title = title, emoji = emoji, persona = persona, goal = goal, missions = missions)

    private fun p(template: String, meaning: String, category: String, vararg ex: Pair<String, String>) =
        Seed.SeedPattern(template, meaning, category, ex.toList())

    val travel = Field(
        "TRAVEL", "✈️", "여행", "공항·입국·호텔·교통·관광에서 바로 쓰는 말", "traveling abroad: airport, immigration, hotel, transport and sightseeing",
        "travel",
        """
        boarding gate|ˈbɔːrdɪŋ ɡeɪt|탑승구|Our boarding gate has changed to gate twelve.|탑승구가 12번으로 바뀌었어요.|🛫
        layover|ˈleɪoʊvər|경유 대기|We have a three-hour layover in Tokyo.|도쿄에서 세 시간 경유 대기가 있어요.|⏳
        customs|ˈkʌstəmz|세관|Do I need to declare this at customs?|이걸 세관에 신고해야 하나요?|🛃
        immigration|ˌɪmɪˈɡreɪʃən|입국 심사|The line at immigration was very long.|입국 심사 줄이 아주 길었어요.|🛂
        check-in|ˈtʃek ɪn|체크인, 탑승 수속|Check-in starts at three p.m.|체크인은 오후 3시부터예요.|🏨
        check-out|ˈtʃek aʊt|체크아웃|What time is check-out?|체크아웃은 몇 시예요?|🔑
        round trip|ˌraʊnd ˈtrɪp|왕복|I'd like a round trip ticket to Paris.|파리 왕복표 주세요.|🔁
        one way|ˌwʌn ˈweɪ|편도|Is this ticket one way?|이 표는 편도인가요?|➡️
        rental car|ˈrentəl kɑːr|렌터카|We picked up our rental car at the airport.|공항에서 렌터카를 받았어요.|🚗
        fare|fer|(교통) 요금|How much is the taxi fare to downtown?|시내까지 택시 요금이 얼마예요?|💵
        platform|ˈplætfɔːrm|승강장|The train leaves from platform five.|기차는 5번 승강장에서 출발해요.|🚉
        landmark|ˈlændmɑːrk|명소, 랜드마크|The tower is the city's most famous landmark.|그 탑은 이 도시의 가장 유명한 명소예요.|🗼
        guided tour|ˌɡaɪdɪd ˈtʊr|가이드 투어|Is there a guided tour in English?|영어 가이드 투어가 있나요?|🧑‍🏫
        admission|ədˈmɪʃən|입장(료)|Admission is free on Sundays.|일요일에는 입장료가 무료예요.|🎟️
        lost and found|ˌlɔːst ən ˈfaʊnd|분실물 보관소|Let's check the lost and found.|분실물 보관소에 가 보자.|🧳
        exchange rate|ɪksˈtʃeɪndʒ reɪt|환율|What's the exchange rate today?|오늘 환율이 어떻게 돼요?|💱
        travel insurance|ˈtrævəl ɪnˈʃʊrəns|여행자 보험|Did you buy travel insurance?|여행자 보험 들었어요?|🩹
        jet lag|ˈdʒet læɡ|시차 피로|I still have jet lag.|아직 시차 때문에 피곤해요.|😵
        """,
        listOf(
            "My luggage didn't arrive, so I'd like to file a report with the airline." to "짐이 도착하지 않아서 항공사에 신고하고 싶어요.",
            "Excuse me, is this the right platform for the train to the airport?" to "실례지만 공항 가는 기차는 이 승강장이 맞나요?",
            "I'm here on vacation for a week, and I'm staying at a hotel downtown." to "일주일 휴가로 왔고 시내 호텔에 묵어요.",
            "Could we get a room with a view of the ocean if one is available?" to "가능하면 바다가 보이는 방으로 주실 수 있나요?",
            "How long does it take to get to the old town by bus from here?" to "여기서 버스로 구시가지까지 얼마나 걸려요?",
            "We'd like to return the rental car at a different location, is that possible?" to "렌터카를 다른 지점에 반납하고 싶은데 가능한가요?",
            "Is there a guided tour in English, and how much is the admission fee?" to "영어 가이드 투어가 있나요? 입장료는 얼마예요?",
            "Our flight was canceled, so we need a hotel for tonight and a new ticket for tomorrow." to "비행기가 취소돼서 오늘 밤 묵을 호텔과 내일 표가 필요해요.",
        ),
        listOf(
            p("Is it possible to ~?", "~하는 게 가능한가요?", "여행",
                "Is it possible to change my seat?" to "좌석을 바꿀 수 있나요?",
                "Is it possible to check in early?" to "일찍 체크인할 수 있나요?"),
            p("How long does it take to ~?", "~하는 데 얼마나 걸려요?", "여행",
                "How long does it take to get to the airport?" to "공항까지 얼마나 걸려요?",
                "How long does it take to walk there?" to "거기까지 걸어서 얼마나 걸려요?"),
            p("I'm here for ~", "~하러 왔어요", "여행",
                "I'm here for sightseeing." to "관광하러 왔어요.",
                "I'm here for a business meeting." to "업무 회의 때문에 왔어요."),
            p("Where can I ~?", "어디서 ~할 수 있어요?", "여행",
                "Where can I buy a subway ticket?" to "지하철 표는 어디서 살 수 있어요?",
                "Where can I catch a taxi?" to "택시는 어디서 탈 수 있어요?"),
        ),
        listOf(
            scenario("TRAVEL", "입국 심사", "🛂",
                "an immigration officer named Officer Brown at an international airport",
                "The learner goes through immigration: answers questions about the purpose of the visit, length of stay and where they are staying.",
                "방문 목적 말하기\n머무는 기간 말하기\n숙소 말하기"),
            scenario("TRAVEL", "렌터카 빌리기", "🚗",
                "a rental car agent named Kate at the airport counter",
                "The learner rents a car: chooses the car size, asks about insurance and the fuel policy, and confirms the return time.",
                "차 크기 고르기\n보험 물어보기\n반납 시간 확인하기"),
            scenario("TRAVEL", "분실 수하물 신고", "🧳",
                "an airline baggage service agent named Tom",
                "The learner reports lost luggage, describes the bag and arranges delivery to the hotel.",
                "가방 생김새 설명하기\n연락처 알려 주기\n호텔로 배달 요청하기"),
        ),
        chapterTitle = "여행 실전 (공항·입국·교통)",
    )

    val business = Field(
        "BUSINESS", "💼", "비즈니스", "견적·계약·이메일·협상·해외 거래", "international business: quotations, contracts, emails, negotiation and sales",
        "work",
        """
        quotation|kwoʊˈteɪʃən|견적서|Could you send us a quotation by Friday?|금요일까지 견적서를 보내 주시겠어요?|🧾
        contract|ˈkɑːntrækt|계약(서)|We signed a three-year contract.|3년 계약을 맺었어요.|✍️
        invoice|ˈɪnvɔɪs|청구서, 송장|I'll send the invoice today.|오늘 청구서를 보내 드릴게요.|💳
        revenue|ˈrevənuː|매출|Our revenue grew by fifteen percent.|매출이 15% 늘었어요.|💰
        profit margin|ˈprɑːfɪt ˌmɑːrdʒɪn|이익률|The profit margin is too low.|이익률이 너무 낮아요.|📊
        market share|ˌmɑːrkɪt ˈʃer|시장 점유율|We want to increase our market share in Europe.|유럽에서 시장 점유율을 높이고 싶어요.|🥧
        stakeholder|ˈsteɪkhoʊldər|이해관계자|We need approval from all stakeholders.|모든 이해관계자의 승인이 필요해요.|👥
        follow up|ˌfɑːloʊ ˈʌp|후속 연락하다|I'll follow up with an email.|이메일로 다시 연락드릴게요.|📧
        deliverable|dɪˈlɪvərəbəl|산출물, 결과물|The main deliverable is the final report.|주요 산출물은 최종 보고서예요.|📦
        milestone|ˈmaɪlstoʊn|주요 단계, 이정표|We reached an important milestone this week.|이번 주에 중요한 단계를 달성했어요.|🚩
        approval|əˈpruːvəl|승인|We are waiting for approval from headquarters.|본사 승인을 기다리고 있어요.|👍
        presentation|ˌprezənˈteɪʃən|발표|I have a presentation tomorrow morning.|내일 아침에 발표가 있어요.|🎤
        estimate|ˈestɪmət|추정치, 견적|This is just a rough estimate.|이건 대략적인 추정치예요.|🧮
        headquarters|ˈhedkwɔːrtərz|본사|Our headquarters is in Seoul.|본사는 서울에 있어요.|🏢
        overseas|ˌoʊvərˈsiːz|해외의, 해외로|He is in charge of overseas sales.|그는 해외 영업 담당이에요.|🌏
        partnership|ˈpɑːrtnərʃɪp|협력 관계, 제휴|We hope to build a long-term partnership.|장기적인 협력 관계를 만들고 싶어요.|🤝
        confidential|ˌkɑːnfɪˈdenʃəl|기밀의|This document is confidential.|이 문서는 기밀이에요.|🔒
        ASAP|ˌeɪ es eɪ ˈpiː|가능한 한 빨리|Please reply ASAP.|가능한 한 빨리 답장 주세요.|⏰
        """,
        listOf(
            "If you can reduce the price by five percent, we are ready to sign the contract this month." to "가격을 5% 낮춰 주시면 이번 달에 계약할 준비가 돼 있어요.",
            "I'm writing to follow up on the quotation we sent you last week." to "지난주에 보내 드린 견적서 관련해서 다시 연락드립니다.",
            "Please find attached the revised proposal, which reflects your comments from the meeting." to "회의 때 주신 의견을 반영한 수정 제안서를 첨부합니다.",
            "Would it be possible to move the delivery date forward by one week?" to "납기를 일주일 앞당기는 것이 가능할까요?",
            "Our revenue grew last quarter, but the profit margin was lower than we expected." to "지난 분기에 매출은 늘었지만 이익률은 예상보다 낮았어요.",
            "I'll check with our headquarters and get back to you by tomorrow afternoon." to "본사에 확인하고 내일 오후까지 다시 연락드릴게요.",
            "We are looking for a long-term partner who can supply high-quality parts at a stable price." to "좋은 품질의 부품을 안정적인 가격에 공급할 수 있는 장기 파트너를 찾고 있어요.",
            "Thank you for your time today, and I look forward to working with you." to "오늘 시간 내 주셔서 감사합니다. 함께 일하기를 기대합니다.",
        ),
        listOf(
            p("I'm writing to ~", "~하려고 연락드립니다 (이메일 첫 문장)", "비즈니스",
                "I'm writing to confirm our meeting next week." to "다음 주 회의를 확인하려고 연락드립니다.",
                "I'm writing to ask about your new product." to "신제품에 대해 여쭤보려고 연락드립니다."),
            p("Please find attached ~", "~을 첨부합니다", "비즈니스",
                "Please find attached the invoice for May." to "5월 청구서를 첨부합니다.",
                "Please find attached our latest price list." to "최신 가격표를 첨부합니다."),
            p("Would it be possible to ~?", "~하는 것이 가능할까요?", "비즈니스",
                "Would it be possible to extend the deadline?" to "마감을 연장하는 것이 가능할까요?",
                "Would it be possible to get a discount?" to "할인을 받을 수 있을까요?"),
            p("I'll get back to you ~", "~ 다시 연락드릴게요", "비즈니스",
                "I'll get back to you by Friday." to "금요일까지 다시 연락드릴게요.",
                "I'll get back to you after I check with my team." to "팀과 확인한 뒤 다시 연락드릴게요."),
        ),
        listOf(
            scenario("BUSINESS", "가격 협상", "💲",
                "Laura, a purchasing manager negotiating price and payment terms with the learner, who is a sales manager",
                "Negotiate a deal: price, quantity discount, payment terms and delivery. Push back a little so the learner practices negotiation.",
                "가격 제안하기\n조건 주고받기\n합의 내용 확인하기"),
            scenario("BUSINESS", "해외 바이어 첫 미팅", "🌏",
                "Mr. Smith, an overseas buyer meeting the learner for the first time",
                "First business meeting: small talk, company introduction, product strengths and next steps.",
                "회사 소개하기\n제품 장점 말하기\n다음 단계 제안하기"),
            scenario("BUSINESS", "발표 후 질의응답", "🎤",
                "Rachel, an audience member asking tough questions after the learner's presentation",
                "The learner answers questions after a presentation: clarifies data, handles difficult questions and buys time politely.",
                "질문 다시 확인하기\n근거를 들어 답하기\n모르는 건 나중에 답하겠다고 하기"),
        ),
    )

    val meeting = Field(
        "MEETING", "🗣️", "회의", "회의 진행·의견 말하기·화상 회의·마무리", "business meetings: running a meeting, giving opinions, video calls and wrapping up",
        "meeting",
        """
        minutes|ˈmɪnɪts|회의록|Who is taking the minutes today?|오늘 회의록은 누가 쓰나요?|📝
        action item|ˈækʃən ˌaɪtəm|실행 과제, 할 일|Let's review the action items from last week.|지난주 실행 과제를 검토합시다.|✅
        consensus|kənˈsensəs|합의, 공감대|We reached a consensus on the budget.|예산에 대해 합의했어요.|🤝
        brainstorm|ˈbreɪnstɔːrm|아이디어를 모으다|Let's brainstorm some ideas.|아이디어를 좀 모아 봅시다.|💡
        wrap up|ˌræp ˈʌp|마무리하다|Let's wrap up the meeting.|회의를 마무리합시다.|🎁
        moderator|ˈmɑːdəreɪtər|진행자, 사회자|She will be the moderator today.|오늘은 그녀가 진행을 맡아요.|🎙️
        attendee|əˌtenˈdiː|참석자|All attendees received the agenda.|모든 참석자가 안건을 받았어요.|🙋
        reschedule|riːˈskedʒuːl|일정을 다시 잡다|Can we reschedule the meeting to Thursday?|회의를 목요일로 다시 잡을 수 있을까요?|📆
        on the same page|ɑːn ðə seɪm peɪdʒ|같은 이해인, 생각이 일치하는|Let's make sure we're on the same page.|우리가 같은 이해인지 확인합시다.|📄
        clarify|ˈklærəfaɪ|명확히 하다|Could you clarify what you mean?|무슨 뜻인지 명확히 말씀해 주시겠어요?|🔦
        agree|əˈɡriː|동의하다|I agree with you on that point.|그 점에 대해서는 동의해요.|👍
        disagree|ˌdɪsəˈɡriː|동의하지 않다|I'm afraid I disagree.|죄송하지만 동의하기 어려워요.|🙅
        mute|mjuːt|음소거(하다)|You're on mute.|음소거 상태예요.|🔇
        share my screen|ʃer maɪ skriːn|화면을 공유하다|Let me share my screen.|제 화면을 공유할게요.|🖥️
        interrupt|ˌɪntəˈrʌpt|말을 끊다|Sorry to interrupt, but I have a question.|말씀 중에 죄송하지만 질문이 있어요.|✋
        summarize|ˈsʌməraɪz|요약하다|Let me summarize the main points.|요점을 요약해 볼게요.|🧾
        priority|praɪˈɔːrəti|우선순위|What is our top priority this month?|이번 달 최우선 과제는 무엇인가요?|🥇
        update|ˈʌpdeɪt|진행 상황 (공유)|Can you give us a quick update?|진행 상황을 간단히 공유해 주시겠어요?|🔄
        """,
        listOf(
            "Just to make sure we're on the same page, the deadline for the first draft is next Monday." to "같은 이해인지 확인하자면, 초안 마감은 다음 주 월요일이에요.",
            "Let's move on to the next item on the agenda, which is the budget for next year." to "다음 안건인 내년 예산으로 넘어가죠.",
            "I see your point, but I think we should consider the cost as well." to "무슨 말씀인지 알겠지만 비용도 고려해야 할 것 같아요.",
            "Could you elaborate on how this change will affect the schedule?" to "이 변경이 일정에 어떤 영향을 주는지 자세히 말씀해 주시겠어요?",
            "Sorry, I think you're on mute, so could you say that again?" to "죄송한데 음소거 상태인 것 같아요. 다시 말씀해 주시겠어요?",
            "To sum up, we agreed to delay the launch and focus on quality first." to "정리하면, 출시를 미루고 품질에 먼저 집중하기로 합의했어요.",
            "Who will take care of this action item, and when can we expect an update?" to "이 실행 과제는 누가 맡고, 진행 상황은 언제 들을 수 있을까요?",
            "We're running out of time, so let's continue this discussion in a separate meeting." to "시간이 다 되어 가니 이 논의는 별도 회의에서 이어갑시다.",
        ),
        listOf(
            p("Let's move on to ~", "~으로 넘어갑시다", "회의",
                "Let's move on to the next topic." to "다음 주제로 넘어갑시다.",
                "Let's move on to the sales update." to "영업 현황으로 넘어갑시다."),
            p("I see your point, but ~", "무슨 말씀인지 알지만 ~", "회의",
                "I see your point, but the timeline is too tight." to "무슨 말씀인지 알지만 일정이 너무 빠듯해요.",
                "I see your point, but we have limited resources." to "무슨 말씀인지 알지만 자원이 한정돼 있어요."),
            p("Could you elaborate on ~?", "~에 대해 자세히 말씀해 주시겠어요?", "회의",
                "Could you elaborate on the risks?" to "위험 요소에 대해 자세히 말씀해 주시겠어요?",
                "Could you elaborate on your proposal?" to "제안에 대해 자세히 설명해 주시겠어요?"),
            p("To sum up, ~", "정리하면, ~", "회의",
                "To sum up, we need more time." to "정리하면, 시간이 더 필요해요.",
                "To sum up, the project is on track." to "정리하면, 프로젝트는 예정대로 진행 중이에요."),
        ),
        listOf(
            scenario("MEETING", "회의 시작과 안건 소개", "📋",
                "a colleague named Sarah attending a project meeting that the learner is leading",
                "The learner opens the meeting, introduces the agenda and asks each person for a short update.",
                "회의 시작 인사하기\n안건 소개하기\n진행 상황 물어보기"),
            scenario("MEETING", "반대 의견 정중하게 말하기", "🙋",
                "a senior manager named David who proposes cutting the project budget",
                "The learner politely disagrees, gives reasons and suggests an alternative.",
                "상대 의견 인정하기\n반대 이유 말하기\n대안 제안하기"),
            scenario("MEETING", "화상 회의 문제 해결", "💻",
                "a remote teammate named Emily in a video call with connection and sound problems",
                "Practice video-call phrases: mute, screen sharing, a bad connection and asking someone to repeat.",
                "음소거 알려 주기\n화면 공유하기\n다시 말해 달라고 하기"),
            scenario("MEETING", "회의 마무리와 실행 과제", "✅",
                "a team member named Chris at the end of a meeting",
                "The learner summarizes decisions, assigns action items with owners and deadlines, and schedules the next meeting.",
                "결정 사항 요약하기\n담당자와 기한 정하기\n다음 회의 잡기"),
        ),
    )

    val automotive = Field(
        "AUTOMOTIVE", "🚗", "자동차 엔지니어링", "설계 검토·시험·품질·협력사 대응 (완성차·부품)", "automotive engineering: design review, testing, quality, suppliers and production",
        "auto",
        """
        powertrain|ˈpaʊərtreɪn|파워트레인 (엔진·변속기 등 동력 전달 장치)|The new powertrain improves fuel efficiency by ten percent.|새 파워트레인은 연비를 10% 개선합니다.|⚙️
        chassis|ˈtʃæsi|섀시, 차대|The chassis team is checking the suspension layout.|섀시 팀이 서스펜션 배치를 검토하고 있어요.|🚙
        torque|tɔːrk|토크, 회전력|Please tighten the bolt to the specified torque.|볼트를 규정 토크로 조여 주세요.|🔧
        prototype|ˈproʊtətaɪp|시제품, 시작차|The first prototype will be ready next month.|첫 시제품은 다음 달에 준비됩니다.|🧪
        durability test|ˌdʊrəˈbɪləti test|내구 시험|The part failed the durability test after two hundred hours.|그 부품은 200시간 뒤 내구 시험에서 불합격했어요.|⏱️
        crash test|ˈkræʃ test|충돌 시험|The car received five stars in the crash test.|그 차는 충돌 시험에서 별 다섯 개를 받았어요.|💥
        NVH|ˌen viː ˈeɪtʃ|소음·진동·거슬림 (Noise, Vibration, Harshness)|We need to improve NVH at high speed.|고속에서 NVH를 개선해야 해요.|🔊
        supplier|səˈplaɪər|협력사, 공급업체|The supplier will send new samples on Friday.|협력사가 금요일에 새 샘플을 보낼 거예요.|🏭
        specification|ˌspesɪfɪˈkeɪʃən|사양, 규격 (spec)|Does this part meet the specification?|이 부품이 규격을 만족하나요?|📐
        tolerance|ˈtɑːlərəns|공차 (허용 오차)|The hole diameter is out of tolerance.|구멍 지름이 공차를 벗어났어요.|📏
        ECU|ˌiː siː ˈjuː|전자 제어 장치|We updated the ECU software to fix the problem.|문제를 고치려고 ECU 소프트웨어를 업데이트했어요.|💻
        battery pack|ˈbætəri pæk|배터리 팩|The battery pack is cooled by liquid.|배터리 팩은 액체로 냉각됩니다.|🔋
        thermal management|ˈθɜːrməl ˈmænɪdʒmənt|열 관리|Thermal management is critical for electric vehicles.|전기차에서는 열 관리가 매우 중요해요.|🌡️
        assembly line|əˈsembli laɪn|조립 라인|The assembly line stopped for thirty minutes.|조립 라인이 30분 동안 멈췄어요.|🏗️
        root cause|ˈruːt kɔːz|근본 원인|We are still looking for the root cause.|아직 근본 원인을 찾고 있어요.|🔍
        countermeasure|ˈkaʊntərmeʒər|대책|What is the countermeasure for this defect?|이 불량에 대한 대책은 무엇인가요?|🛡️
        validation|ˌvælɪˈdeɪʃən|검증|Validation testing will take six weeks.|검증 시험은 6주가 걸립니다.|✅
        mass production|ˌmæs prəˈdʌkʃən|양산|Mass production starts in March.|양산은 3월에 시작합니다.|🏭
        recall|ˈriːkɔːl|리콜|The company announced a recall of ten thousand cars.|회사가 차량 1만 대 리콜을 발표했어요.|📢
        warranty claim|ˈwɔːrənti kleɪm|보증 수리 청구|Warranty claims for this part have increased.|이 부품의 보증 수리 청구가 늘었어요.|🧾
        emissions|ɪˈmɪʃənz|배출가스|The new engine meets the latest emissions standards.|새 엔진은 최신 배출가스 기준을 만족합니다.|💨
        ADAS|ˈeɪdæs|첨단 운전자 보조 시스템|ADAS features include lane keeping and emergency braking.|ADAS에는 차선 유지와 긴급 제동 기능이 있어요.|📡
        """,
        listOf(
            "We found that the noise comes from the rear suspension at speeds above eighty kilometers per hour." to "시속 80킬로미터 이상에서 소음이 뒤 서스펜션에서 나는 것을 확인했어요.",
            "The supplier changed the material without notice, so we need to repeat the durability test." to "협력사가 알리지 않고 재질을 바꿔서 내구 시험을 다시 해야 해요.",
            "Could you check whether this dimension is within tolerance before we approve the drawing?" to "도면을 승인하기 전에 이 치수가 공차 안에 있는지 확인해 주시겠어요?",
            "The root cause was a software bug in the ECU, and the countermeasure will be applied next week." to "근본 원인은 ECU 소프트웨어 버그였고, 대책은 다음 주에 적용됩니다.",
            "We need to finish validation testing before the start of mass production in March." to "3월 양산 시작 전에 검증 시험을 끝내야 해요.",
            "The battery temperature rose too quickly during fast charging, so we are reviewing the cooling design." to "급속 충전 중 배터리 온도가 너무 빨리 올라서 냉각 설계를 검토하고 있어요.",
            "Let's compare the test results of the new prototype with the current model." to "새 시제품의 시험 결과를 현재 모델과 비교해 봅시다.",
            "If the part cost goes up again, we will have to find another supplier." to "부품 가격이 또 오르면 다른 협력사를 찾아야 할 거예요.",
        ),
        listOf(
            p("The root cause was ~", "근본 원인은 ~였어요", "자동차 엔지니어링",
                "The root cause was a loose connector." to "근본 원인은 헐거운 커넥터였어요.",
                "The root cause was a wrong torque setting." to "근본 원인은 잘못된 토크 설정이었어요."),
            p("We need to verify ~", "~을 검증해야 해요", "자동차 엔지니어링",
                "We need to verify the new design with a prototype." to "새 설계를 시제품으로 검증해야 해요.",
                "We need to verify the test data again." to "시험 데이터를 다시 검증해야 해요."),
            p("It's within the spec, but ~", "규격 안이긴 하지만 ~", "자동차 엔지니어링",
                "It's within the spec, but it's close to the limit." to "규격 안이긴 하지만 한계에 가까워요.",
                "It's within the spec, but customers may notice the noise." to "규격 안이긴 하지만 고객이 소음을 느낄 수도 있어요."),
            p("This will affect ~", "이건 ~에 영향을 줄 거예요", "자동차 엔지니어링",
                "This will affect the production schedule." to "이건 생산 일정에 영향을 줄 거예요.",
                "This will affect the cost of the vehicle." to "이건 차량 원가에 영향을 줄 거예요."),
        ),
        listOf(
            scenario("AUTOMOTIVE", "협력사 설계 검토 회의", "📐",
                "a supplier engineer named Mark from a parts company, in a design review with the learner, who is an engineer at a car maker",
                "Review a new part design: discuss specifications, tolerances, cost and the prototype schedule. Use realistic automotive engineering terms.",
                "규격 확인하기\n공차 문제 지적하기\n시제품 일정 정하기"),
            scenario("AUTOMOTIVE", "불량 원인 분석 보고 (8D)", "🔍",
                "a quality manager named Ms. Lee from the customer's quality team, asking the learner about a defect found in the field",
                "The learner explains a defect: what happened, the root cause, and temporary and permanent countermeasures, in an 8D report style.",
                "문제 현상 설명하기\n근본 원인 말하기\n대책과 일정 말하기"),
            scenario("AUTOMOTIVE", "시험 결과 공유", "📊",
                "a test engineer named James from the vehicle testing team",
                "Discuss durability, NVH or crash test results, compare them with targets and decide the next steps.",
                "시험 결과 설명하기\n목표와 비교하기\n다음 시험 정하기"),
        ),
    )

    val cae = Field(
        "CAE", "🖥️", "CAE 엔지니어링", "구조·충돌·NVH·유동 해석, 메쉬·경계 조건, 시험 상관성 (설계팀·시험팀·협력사)",
        "CAE (computer-aided engineering) simulation for vehicles and machines: FEA, crash, NVH, fatigue, CFD, meshing, boundary conditions and correlation with physical tests",
        "cae",
        """
        simulation|ˌsɪmjəˈleɪʃən|해석, 시뮬레이션|The simulation shows high stress near the bracket.|해석 결과 브래킷 근처에 응력이 높게 나와요.|🖥️
        finite element analysis|ˈfaɪnaɪt ˈelɪmənt əˈnæləsɪs|유한요소해석 (FEA)|We ran a finite element analysis on the new subframe.|새 서브프레임에 유한요소해석을 돌렸어요.|🧮
        mesh|meʃ|메쉬 (해석용 격자)|The mesh is too coarse around the weld line.|용접선 주변 메쉬가 너무 성겨요.|🕸️
        element size|ˈelɪmənt saɪz|요소 크기|Please use an element size of five millimeters.|요소 크기는 5mm로 해 주세요.|📐
        boundary condition|ˈbaʊndəri kənˈdɪʃən|경계 조건|Check the boundary conditions before you submit the job.|해석을 돌리기 전에 경계 조건을 확인하세요.|🔒
        load case|ˈloʊd keɪs|하중 조건 (로드 케이스)|We have twelve load cases for the durability analysis.|내구 해석에는 하중 조건이 12개 있어요.|🏋️
        stress|stres|응력|The maximum stress exceeds the yield strength.|최대 응력이 항복 강도를 넘어요.|📈
        strain|streɪn|변형률|The plastic strain is concentrated at the corner.|소성 변형률이 모서리에 집중돼요.|〰️
        displacement|dɪsˈpleɪsmənt|변위|The maximum displacement is two millimeters.|최대 변위는 2mm예요.|↔️
        stiffness|ˈstɪfnəs|강성|We need to increase the torsional stiffness of the body.|차체 비틀림 강성을 높여야 해요.|🧱
        natural frequency|ˈnætʃərəl ˈfriːkwənsi|고유 진동수|The first natural frequency is close to the engine idle frequency.|1차 고유 진동수가 엔진 공회전 주파수에 가까워요.|🎵
        mode shape|ˈmoʊd ʃeɪp|모드 형상|Let's look at the mode shape of the steering column.|스티어링 칼럼의 모드 형상을 봅시다.|🌀
        fatigue life|fəˈtiːɡ laɪf|피로 수명|The predicted fatigue life is below the target.|예측 피로 수명이 목표보다 낮아요.|⏳
        crash simulation|ˈkræʃ ˌsɪmjəˈleɪʃən|충돌 해석|The crash simulation predicts intrusion into the cabin.|충돌 해석에서 실내 침입이 예측돼요.|💥
        CFD|ˌsiː ef ˈdiː|전산 유체 해석|We used CFD to optimize the cooling airflow.|냉각 공기 흐름을 최적화하려고 CFD를 썼어요.|🌬️
        solver|ˈsɑːlvər|솔버 (해석 계산 프로그램)|The solver stopped because of a negative volume error.|음수 체적 오류로 솔버가 멈췄어요.|⚙️
        convergence|kənˈvɜːrdʒəns|수렴|The analysis did not reach convergence.|해석이 수렴하지 않았어요.|🎯
        correlation|ˌkɔːrəˈleɪʃən|(시험과 해석의) 상관성|The correlation between test and simulation is good.|시험과 해석의 상관성이 좋아요.|🔗
        material property|məˈtɪriəl ˈprɑːpərti|물성치|Which material properties did you use for this plastic?|이 플라스틱에 어떤 물성치를 썼나요?|🧪
        contact|ˈkɑːntækt|접촉 (조건)|The contact between the two parts is not defined.|두 부품 사이 접촉이 정의되지 않았어요.|🤝
        safety factor|ˈseɪfti ˈfæktər|안전율|The safety factor is only one point two.|안전율이 1.2밖에 안 돼요.|🛡️
        design optimization|dɪˈzaɪn ˌɑːptɪməˈzeɪʃən|설계 최적화|Design optimization reduced the weight by fifteen percent.|설계 최적화로 무게를 15% 줄였어요.|✂️
        hot spot|ˈhɑːt spɑːt|응력 집중부 (핫스팟)|There is a hot spot near the mounting hole.|장착 구멍 근처에 응력 집중부가 있어요.|🔥
        """,
        listOf(
            "The simulation shows a stress concentration near the mounting hole, so we should add a rib there." to "해석 결과 장착 구멍 근처에 응력 집중이 있어서 그곳에 리브를 추가해야 해요.",
            "Before we compare the results, could you check that the boundary conditions match the physical test?" to "결과를 비교하기 전에 경계 조건이 실제 시험과 같은지 확인해 주시겠어요?",
            "The mesh around the weld line is too coarse, so the peak stress may be underestimated." to "용접선 주변 메쉬가 너무 성겨서 최대 응력이 낮게 나왔을 수 있어요.",
            "The first natural frequency of the bracket is too close to the engine excitation frequency." to "브래킷의 1차 고유 진동수가 엔진 가진 주파수에 너무 가까워요.",
            "Our crash simulation correlates well with the test, but the intrusion at the door is still higher." to "충돌 해석이 시험과 잘 맞지만 도어 쪽 침입량은 여전히 더 커요.",
            "The analysis did not converge, so I'm going to refine the contact settings and run it again." to "해석이 수렴하지 않아서 접촉 설정을 다듬고 다시 돌려 볼게요.",
            "Based on the fatigue analysis, the predicted life of this part is below the target." to "피로 해석 결과 이 부품의 예측 수명이 목표보다 낮아요.",
            "If we change the thickness from two to two point five millimeters, the stiffness will improve a lot." to "두께를 2mm에서 2.5mm로 바꾸면 강성이 크게 좋아질 거예요.",
        ),
        listOf(
            p("The simulation shows ~", "해석 결과 ~으로 나와요", "CAE 엔지니어링",
                "The simulation shows high stress at the corner." to "해석 결과 모서리에 응력이 높게 나와요.",
                "The simulation shows that the part is safe." to "해석 결과 그 부품은 안전한 것으로 나와요."),
            p("Compared with the test, ~", "시험과 비교하면 ~", "CAE 엔지니어링",
                "Compared with the test, the simulation is a little too stiff." to "시험과 비교하면 해석이 조금 더 강하게 나와요.",
                "Compared with the test, the peak load is slightly lower." to "시험과 비교하면 최대 하중이 조금 낮아요."),
            p("We assumed ~", "~라고 가정했어요", "CAE 엔지니어링",
                "We assumed a fixed constraint at the bolt holes." to "볼트 구멍을 완전 고정으로 가정했어요.",
                "We assumed the material is linear elastic." to "재료가 선형 탄성이라고 가정했어요."),
            p("I'd recommend ~", "~하는 것을 추천해요", "CAE 엔지니어링",
                "I'd recommend adding a rib here." to "여기에 리브를 추가하는 걸 추천해요.",
                "I'd recommend refining the mesh first." to "먼저 메쉬를 더 촘촘하게 하는 걸 추천해요."),
        ),
        listOf(
            scenario("CAE", "설계팀에 해석 결과 보고", "📊",
                "a design engineer named Kevin who owns the part and wants a quick answer about whether his design passes",
                "The learner, a CAE engineer, reports simulation results: explains the model and load cases, compares results with targets, points out hot spots and proposes design changes. Use realistic CAE terms.",
                "해석 조건 설명하기\n결과와 목표 비교하기\n설계 변경 제안하기"),
            scenario("CAE", "시험·해석 상관성 회의", "🔗",
                "a test engineer named Anna whose physical test results do not match the learner's simulation",
                "Discuss why the test and the simulation differ (boundary conditions, material data, mesh, contact) and agree on how to improve the correlation.",
                "차이 설명하기\n원인 가설 말하기\n다음 확인 사항 정하기"),
            scenario("CAE", "해외 협력사와 해석 조건 협의", "🌏",
                "Dr. Becker, a CAE specialist at an overseas engineering partner",
                "Agree on analysis conditions with a partner: mesh size, material models, load cases, solver settings and when the results will be delivered.",
                "메쉬·물성치 조건 맞추기\n하중 조건 확인하기\n결과 제출 일정 정하기"),
        ),
    )

    val shipbuilding = Field(
        "SHIPBUILDING", "🚢", "조선·해양", "선주·선급 대응, 공정 진척, 시운전·인도", "shipbuilding and offshore: ship owners, classification surveys, block erection, outfitting, sea trials and delivery",
        "ship",
        """
        hull|hʌl|선체|The hull is painted to prevent corrosion.|선체는 부식을 막기 위해 도장합니다.|🚢
        bow|baʊ|선수 (배의 앞부분)|The damage was found near the bow.|손상은 선수 근처에서 발견됐어요.|⬆️
        stern|stɜːrn|선미 (배의 뒷부분)|The engine room is located at the stern.|기관실은 선미에 있어요.|⬇️
        keel|kiːl|용골|Keel laying is an important milestone.|용골 거치는 중요한 공정 단계예요.|⚓
        deck|dek|갑판|Please wear a helmet on the deck.|갑판에서는 안전모를 써 주세요.|🪖
        bulkhead|ˈbʌlkhed|격벽|The bulkhead divides the cargo holds.|격벽이 화물창을 나눠요.|🧱
        block|blɑːk|블록 (선체 조립 단위)|Each block weighs about three hundred tons.|블록 하나의 무게는 약 300톤이에요.|🧊
        erection|ɪˈrekʃən|탑재 (블록을 도크에서 조립)|Block erection will start next week.|블록 탑재는 다음 주에 시작해요.|🏗️
        dry dock|ˈdraɪ dɑːk|드라이 도크|The ship is now in the dry dock.|배는 지금 드라이 도크에 있어요.|🛠️
        launching|ˈlɔːntʃɪŋ|진수|The launching ceremony is on Friday.|진수식은 금요일이에요.|🎉
        sea trial|ˈsiː traɪəl|시운전|The sea trial was successful.|시운전은 성공적이었어요.|🌊
        delivery|dɪˈlɪvəri|인도|Delivery to the owner is scheduled for June.|선주 인도는 6월로 예정돼 있어요.|🤝
        ship owner|ˈʃɪp oʊnər|선주|The ship owner wants to change the design.|선주가 설계를 바꾸고 싶어 해요.|👔
        classification society|ˌklæsɪfɪˈkeɪʃən səˈsaɪəti|선급 (선박 검사 기관)|The classification society approved the drawings.|선급이 도면을 승인했어요.|📜
        surveyor|sərˈveɪər|검사관|The surveyor will inspect the welding tomorrow.|검사관이 내일 용접을 검사할 거예요.|🕵️
        welding|ˈweldɪŋ|용접|The welding must be checked by ultrasonic testing.|용접은 초음파 검사로 확인해야 해요.|🔥
        outfitting|ˈaʊtfɪtɪŋ|의장 (배관·전기·설비 설치)|Outfitting work is about eighty percent complete.|의장 작업은 약 80% 완료됐어요.|🔩
        ballast tank|ˈbæləst tæŋk|밸러스트 탱크 (평형수 탱크)|We need to inspect the ballast tanks.|밸러스트 탱크를 검사해야 해요.|💧
        propeller|prəˈpelər|프로펠러|The propeller was installed yesterday.|프로펠러는 어제 설치됐어요.|🌀
        rudder|ˈrʌdər|타 (방향키)|The rudder test is part of the sea trial.|타 시험은 시운전의 일부예요.|🧭
        LNG carrier|ˌel en ˈdʒiː ˈkæriər|LNG 운반선|Korea builds many LNG carriers.|한국은 LNG 운반선을 많이 만들어요.|⛽
        cargo hold|ˈkɑːrɡoʊ hoʊld|화물창|The cargo hold must be clean before loading.|싣기 전에 화물창이 깨끗해야 해요.|📦
        """,
        listOf(
            "The erection of the engine room blocks is two days behind schedule because of the bad weather." to "궂은 날씨 때문에 기관실 블록 탑재가 일정보다 이틀 늦어졌어요.",
            "During the sea trial, the vessel reached its contract speed and passed the noise and vibration tests." to "시운전 중에 선박은 계약 속도에 도달했고 소음·진동 시험도 통과했어요.",
            "The surveyor from the classification society will inspect the welding of the cargo tanks tomorrow morning." to "선급 검사관이 내일 아침 화물 탱크 용접을 검사할 거예요.",
            "The ship owner requested a change to the accommodation layout, which may affect the delivery date." to "선주가 거주구 배치 변경을 요청했는데, 인도 날짜에 영향을 줄 수 있어요.",
            "We will complete the outfitting work in the engine room before the launching ceremony." to "진수식 전에 기관실 의장 작업을 끝낼 거예요.",
            "Could you confirm whether the paint inspection for the ballast tanks has been approved?" to "밸러스트 탱크 도장 검사가 승인됐는지 확인해 주시겠어요?",
            "Safety is our top priority, so everyone must wear a harness when working at height." to "안전이 최우선이므로 높은 곳에서 작업할 때는 모두 안전벨트를 착용해야 해요.",
            "This LNG carrier is the third of four sister ships ordered by the same owner." to "이 LNG 운반선은 같은 선주가 주문한 자매선 네 척 중 세 번째 배예요.",
        ),
        listOf(
            p("~ is behind schedule", "~이 일정보다 늦어요", "조선·해양",
                "The piping work is behind schedule." to "배관 작업이 일정보다 늦어요.",
                "Block erection is two days behind schedule." to "블록 탑재가 일정보다 이틀 늦어요."),
            p("Could you confirm whether ~?", "~인지 확인해 주시겠어요?", "조선·해양",
                "Could you confirm whether the drawing was approved?" to "도면이 승인됐는지 확인해 주시겠어요?",
                "Could you confirm whether the surveyor is coming today?" to "검사관이 오늘 오시는지 확인해 주시겠어요?"),
            p("We will ~ before the sea trial", "시운전 전에 ~할 거예요", "조선·해양",
                "We will finish the painting before the sea trial." to "시운전 전에 도장을 끝낼 거예요.",
                "We will test the alarm system before the sea trial." to "시운전 전에 경보 시스템을 시험할 거예요."),
            p("The ship owner requested ~", "선주가 ~을 요청했어요", "조선·해양",
                "The ship owner requested an extra inspection." to "선주가 추가 검사를 요청했어요.",
                "The ship owner requested a weekly progress report." to "선주가 주간 진척 보고서를 요청했어요."),
        ),
        listOf(
            scenario("SHIPBUILDING", "선주 감독관 진척 회의", "🚢",
                "Mr. Hansen, the ship owner's site supervisor at the shipyard",
                "Weekly progress meeting: the learner reports the schedule status (block erection, outfitting), explains delays and answers the owner's requests. Use realistic shipbuilding terms.",
                "공정 진척 보고하기\n지연 이유 설명하기\n선주 요청에 답하기"),
            scenario("SHIPBUILDING", "선급 검사 대응", "📜",
                "Ms. Park, a surveyor from the classification society inspecting welding and tanks",
                "The learner guides the inspection, answers questions about welding and test records, and responds politely to a finding.",
                "검사 일정 안내하기\n기록 설명하기\n지적 사항 조치 약속하기"),
            scenario("SHIPBUILDING", "시운전 브리핑", "🌊",
                "Captain Olsen, the master in charge of the sea trial",
                "Brief the sea trial plan: test items (speed, rudder, vibration), safety rules and the schedule, then discuss the results.",
                "시운전 항목 설명하기\n안전 수칙 말하기\n결과 공유하기"),
        ),
    )

    val manufacturing = Field(
        "MANUFACTURING", "🏭", "제조·품질", "생산·불량·검사·심사·납기 (공장 현장)", "manufacturing and quality: production lines, defects, inspection, audits and delivery",
        "mfg",
        """
        defect|ˈdiːfekt|불량, 결함|We found a defect on the surface.|표면에서 불량을 발견했어요.|❗
        yield|jiːld|수율|Our yield improved to ninety-five percent.|수율이 95%로 개선됐어요.|📈
        inspection|ɪnˈspekʃən|검사|Every part goes through a final inspection.|모든 부품은 최종 검사를 거칩니다.|🔎
        batch|bætʃ|로트, 한 번에 만든 묶음|This batch was produced on Monday.|이 로트는 월요일에 생산됐어요.|📦
        corrective action|kəˈrektɪv ˈækʃən|시정 조치|Please submit a corrective action report.|시정 조치 보고서를 제출해 주세요.|🛠️
        audit|ˈɔːdɪt|심사, 감사|The customer audit is next Thursday.|고객 심사는 다음 주 목요일이에요.|📋
        lead time|ˈliːd taɪm|리드 타임 (주문부터 납품까지)|The lead time is about four weeks.|리드 타임은 약 4주예요.|⏳
        bottleneck|ˈbɑːtəlnek|병목|Painting is the bottleneck in our process.|도장이 우리 공정의 병목이에요.|🍾
        throughput|ˈθruːpʊt|처리량, 생산량|We need to increase throughput by twenty percent.|처리량을 20% 늘려야 해요.|⚡
        downtime|ˈdaʊntaɪm|비가동 시간|Unplanned downtime costs a lot of money.|계획에 없던 비가동은 비용이 많이 들어요.|⏸️
        maintenance|ˈmeɪntənəns|유지 보수, 정비|The machine is under maintenance.|그 기계는 정비 중이에요.|🔧
        raw material|ˌrɔː məˈtɪriəl|원자재|Raw material prices have gone up.|원자재 가격이 올랐어요.|🪨
        inventory|ˈɪnvəntɔːri|재고|We have enough inventory for two weeks.|2주 치 재고가 있어요.|🏬
        shipment|ˈʃɪpmənt|출하, 선적|The shipment will leave the factory tomorrow.|출하분은 내일 공장을 떠나요.|🚚
        safety|ˈseɪfti|안전|Safety comes first on the shop floor.|현장에서는 안전이 최우선이에요.|🦺
        procedure|prəˈsiːdʒər|절차|Please follow the standard procedure.|표준 절차를 따라 주세요.|📑
        sample|ˈsæmpəl|샘플, 시료|We will send three samples for testing.|시험용 샘플 세 개를 보내 드릴게요.|🧪
        measurement|ˈmeʒərmənt|측정, 측정값|The measurement shows a small deviation.|측정값에 작은 편차가 있어요.|📏
        """,
        listOf(
            "Please hold the shipment until the inspection results are confirmed by the quality team." to "품질팀이 검사 결과를 확인할 때까지 출하를 보류해 주세요.",
            "The defect rate went up last week because a new operator skipped one step of the procedure." to "신규 작업자가 절차 한 단계를 건너뛰어서 지난주 불량률이 올라갔어요.",
            "To prevent this from happening again, we added a sensor that checks every part automatically." to "재발을 막기 위해 모든 부품을 자동으로 검사하는 센서를 추가했어요.",
            "Our lead time is four weeks, but we can deliver faster if you confirm the order today." to "리드 타임은 4주지만 오늘 주문을 확정해 주시면 더 빨리 납품할 수 있어요.",
            "The main bottleneck is the painting process, which runs at full capacity every day." to "가장 큰 병목은 도장 공정인데, 매일 최대로 가동하고 있어요.",
            "We will send you the corrective action report by the end of this week." to "이번 주말까지 시정 조치 보고서를 보내 드릴게요.",
            "Unplanned downtime on line two cost us almost a full day of production." to "2라인의 계획에 없던 비가동으로 거의 하루 치 생산을 잃었어요.",
            "Before the customer audit, let's make sure all our documents are up to date." to "고객 심사 전에 모든 문서가 최신인지 확인합시다.",
        ),
        listOf(
            p("Please hold ~ until further notice", "추가 안내가 있을 때까지 ~을 보류해 주세요", "제조·품질",
                "Please hold the shipment until further notice." to "추가 안내가 있을 때까지 출하를 보류해 주세요.",
                "Please hold this batch until further notice." to "추가 안내가 있을 때까지 이 로트를 보류해 주세요."),
            p("To prevent this from happening again, ~", "재발을 막기 위해 ~", "제조·품질",
                "To prevent this from happening again, we changed the procedure." to "재발을 막기 위해 절차를 바꿨어요.",
                "To prevent this from happening again, we will train all operators." to "재발을 막기 위해 모든 작업자를 교육할 거예요."),
            p("The defect rate is ~", "불량률은 ~이에요", "제조·품질",
                "The defect rate is below one percent." to "불량률은 1% 미만이에요.",
                "The defect rate is higher than last month." to "불량률이 지난달보다 높아요."),
            p("We are running at ~ capacity", "~ 가동률로 돌리고 있어요", "제조·품질",
                "We are running at full capacity." to "최대로 가동하고 있어요.",
                "We are running at about seventy percent capacity." to "약 70% 가동률로 돌리고 있어요."),
        ),
        listOf(
            scenario("MANUFACTURING", "고객 공장 심사", "🏭",
                "Ms. Weber, a supplier quality auditor from a European customer visiting the learner's factory",
                "The learner guides a factory audit: explains the process flow, inspection and traceability, and answers audit questions.",
                "공정 흐름 설명하기\n검사 방법 말하기\n추적 관리 설명하기"),
            scenario("MANUFACTURING", "납기 지연 협의", "🚚",
                "John, a purchasing manager from a customer who is upset about a late shipment",
                "The learner apologizes, explains the reason for the delay, proposes a recovery plan and a new delivery date.",
                "사과하기\n지연 이유 설명하기\n새 납기 제안하기"),
        ),
    )

    val all: List<Field> = listOf(travel, business, meeting, automotive, cae, shipbuilding, manufacturing)

    fun byId(id: String?): Field? = all.firstOrNull { it.id == id }

    /** 첫 실행에서 고른 목표에 맞는 분야 (없으면 null) */
    fun forGoal(goal: String?): Field? = all.firstOrNull { it.goal == goal }
}
