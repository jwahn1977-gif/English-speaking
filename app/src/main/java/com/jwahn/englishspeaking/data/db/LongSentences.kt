package com.jwahn.englishspeaking.data.db

/** 긴 문장 연습용 내장 문장 (자체 제작). level 1 쉬움, 2 보통, 3 어려움 */
object LongSentences {
    data class Item(val en: String, val ko: String, val level: Int)

    val all: List<Item> = listOf(
        // 쉬움
        Item("I usually take the bus to work in the morning.", "나는 보통 아침에 버스를 타고 출근해요.", 1),
        Item("Could you tell me how to get to the station?", "역에 어떻게 가는지 알려 주시겠어요?", 1),
        Item("I'd like to order a large latte with oat milk, please.", "오트 우유로 라테 큰 사이즈 하나 주세요.", 1),
        Item("We are going to visit my grandparents this weekend.", "우리는 이번 주말에 조부모님 댁에 갈 거예요.", 1),
        Item("My daughter wants to learn how to swim this summer.", "딸이 이번 여름에 수영을 배우고 싶어 해요.", 1),
        Item("Can I pay by card, or do you only take cash?", "카드로 내도 되나요, 아니면 현금만 받나요?", 1),
        Item("It was raining so hard that we stayed at home all day.", "비가 너무 많이 와서 우리는 하루 종일 집에 있었어요.", 1),
        Item("I'm sorry, but I don't understand what you just said.", "죄송하지만 방금 하신 말씀을 이해하지 못했어요.", 1),
        Item("Let's meet in front of the cafe at seven o'clock.", "7시에 카페 앞에서 만나요.", 1),
        Item("I have been learning English for about three months.", "영어를 배운 지 세 달 정도 됐어요.", 1),
        Item("Is there a pharmacy near here that is open late?", "이 근처에 늦게까지 여는 약국이 있나요?", 1),
        Item("Thank you so much for helping me with my bags.", "가방 드는 걸 도와주셔서 정말 감사해요.", 1),
        // 보통
        Item("If you have time after work, why don't we grab dinner together near the office?", "퇴근 후에 시간 있으면 회사 근처에서 같이 저녁 먹을래요?", 2),
        Item("I was going to call you yesterday, but I completely forgot because I was so busy.", "어제 전화하려고 했는데 너무 바빠서 완전히 잊어버렸어요.", 2),
        Item("The hotel staff told us that breakfast is served from seven to ten every morning.", "호텔 직원이 조식은 매일 아침 7시부터 10시까지라고 했어요.", 2),
        Item("Could you speak a little more slowly, because English is not my first language?", "영어가 모국어가 아니라서 조금만 더 천천히 말해 주시겠어요?", 2),
        Item("When I was a child, I used to spend every summer at my grandmother's house in the countryside.", "어렸을 때 나는 여름마다 시골 할머니 댁에서 지내곤 했어요.", 2),
        Item("I'm thinking of changing my job, but I'm worried about finding something better.", "이직을 생각 중인데 더 좋은 곳을 찾을 수 있을지 걱정돼요.", 2),
        Item("Before we start the meeting, let me quickly go over today's agenda with everyone.", "회의를 시작하기 전에 오늘 안건을 빠르게 함께 훑어볼게요.", 2),
        Item("My flight was delayed for three hours, so I missed my connection in Tokyo.", "비행기가 세 시간 지연돼서 도쿄에서 연결편을 놓쳤어요.", 2),
        Item("I'd appreciate it if you could send me the file by the end of the day.", "오늘 중으로 파일을 보내 주시면 감사하겠습니다.", 2),
        Item("The doctor said I should get more sleep and drink more water every day.", "의사 선생님이 매일 잠을 더 자고 물을 더 마시라고 했어요.", 2),
        Item("We decided to stay home this weekend because the weather forecast said it would rain.", "일기예보에서 비가 온다고 해서 이번 주말엔 집에 있기로 했어요.", 2),
        Item("Excuse me, I think there is a mistake on the bill because we didn't order this.", "실례지만 이건 주문하지 않았는데 계산서가 잘못된 것 같아요.", 2),
        // 어려움
        Item("Although the project took much longer than we expected, the whole team learned a lot from the experience.", "프로젝트가 예상보다 훨씬 오래 걸렸지만 팀 전체가 그 경험에서 많이 배웠어요.", 3),
        Item("What I like most about living in this city is that there is always something interesting to do on weekends.", "이 도시에 사는 것의 가장 좋은 점은 주말마다 늘 재미있는 할 거리가 있다는 거예요.", 3),
        Item("If I had known that the store would be closed today, I would have come yesterday instead.", "가게가 오늘 문을 닫는 줄 알았다면 대신 어제 왔을 거예요.", 3),
        Item("The more you practice speaking out loud every day, the more natural and confident your English will become.", "매일 소리 내어 말하기를 연습할수록 영어가 더 자연스럽고 자신감 있게 될 거예요.", 3),
        Item("I really appreciate your feedback, and I'll make sure to apply it to the next version of the report.", "피드백 정말 감사드리고, 다음 보고서에 꼭 반영하겠습니다.", 3),
        Item("Many experts believe that working from home can improve productivity, as long as people have a quiet place to focus.", "많은 전문가들은 집중할 조용한 공간만 있다면 재택근무가 생산성을 높일 수 있다고 봐요.", 3),
        Item("Could you let me know which option you prefer, so that we can book the tickets before the prices go up?", "가격이 오르기 전에 표를 예약할 수 있게 어떤 쪽이 좋은지 알려 주시겠어요?", 3),
        Item("Not only did she finish the marathon, but she also raised money for a children's hospital in her town.", "그녀는 마라톤을 완주했을 뿐 아니라 동네 어린이 병원을 위한 기금도 모았어요.", 3),
        Item("By the time we arrived at the theater, the movie had already started, so we had to wait for the next show.", "우리가 극장에 도착했을 때는 영화가 이미 시작해서 다음 회차를 기다려야 했어요.", 3),
        Item("One of the best ways to remember new words is to use them in your own sentences as soon as possible.", "새 단어를 기억하는 가장 좋은 방법 중 하나는 가능한 한 빨리 내 문장에 넣어 써 보는 거예요.", 3),
    )
}
