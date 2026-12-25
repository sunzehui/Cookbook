// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import java.util.ArrayList;
import java.util.List;

/**
 * Provides curated, authentic starter recipes so new users can explore scaling,
 * unit conversion, timers, meal planning, and grocery generation immediately.
 */
public final class SampleRecipeSeeder {

    private SampleRecipeSeeder() {
    }

    public static List<RecipeEntity> createStarterRecipes() {
        return createStarterRecipes(LanguageHelper.LANGUAGE_ENGLISH);
    }

    /** Starter recipes in Hindi when Hindi is the selected app language. */
    public static List<RecipeEntity> createStarterRecipes(boolean hindi) {
        return createStarterRecipes(hindi ? LanguageHelper.LANGUAGE_HINDI : LanguageHelper.LANGUAGE_ENGLISH);
    }

    /** Starter recipes in Hindi, Marathi, or English depending on {@code languageCode}. */
    public static List<RecipeEntity> createStarterRecipes(String languageCode) {
        List<RecipeEntity> starters = new ArrayList<>();

        RecipeEntity dalTadka = new RecipeEntity(
                "Grandma's Dal Tadka",
                "Dadi",
                "Main Course",
                ""
        );
        dalTadka.setDifficulty("Easy");
        dalTadka.setPrepTimeMinutes(10);
        dalTadka.setCookTimeMinutes(25);
        dalTadka.setServings(4);
        dalTadka.setOccasion("Everyday Comfort");
        dalTadka.setIngredients(
                "1 cup Toor Dal (split pigeon peas)\n"
                        + "3 cups Water\n"
                        + "1/2 tsp Turmeric powder\n"
                        + "2 tbsp Ghee\n"
                        + "1 tsp Cumin seeds\n"
                        + "4 cloves Garlic, finely chopped\n"
                        + "1 medium Onion, finely chopped\n"
                        + "2 medium Tomatoes, chopped\n"
                        + "1 tsp Kashmiri red chili powder\n"
                        + "1 pinch Hing (asafoetida)\n"
                        + "Salt to taste\n"
                        + "2 tbsp Fresh coriander leaves"
        );
        dalTadka.setInstructions(
                "1. Rinse 1 cup toor dal thoroughly and soak for 15 minutes.\n"
                        + "2. Pressure cook the dal with 3 cups water, turmeric, and salt for 3 whistles until soft.\n"
                        + "3. Whisk the cooked dal gently until creamy and keep warm on low heat.\n"
                        + "4. Heat 2 tbsp ghee in a small tadka pan and splutter cumin seeds and hing.\n"
                        + "5. Add chopped garlic and onions; saute until golden brown.\n"
                        + "6. Stir in tomatoes and red chili powder, cooking until the ghee separates.\n"
                        + "7. Pour the sizzling tadka over the dal, garnish with coriander, and serve hot with steamed rice."
        );
        dalTadka.setSecretTip("Finish with a tiny pinch of kasuri methi crushed between your palms right before serving.");
        dalTadka.setCookingNotes("Add 1/2 cup warm water if the dal thickens after standing.");
        dalTadka.setCalories("280");
        dalTadka.setProtein("14");
        dalTadka.setCarbs("42");
        dalTadka.setFats("7");
        starters.add(dalTadka);

        RecipeEntity masalaChai = new RecipeEntity(
                "Kadak Masala Chai",
                "Mom",
                "Beverages",
                ""
        );
        masalaChai.setDifficulty("Easy");
        masalaChai.setPrepTimeMinutes(5);
        masalaChai.setCookTimeMinutes(10);
        masalaChai.setServings(2);
        masalaChai.setOccasion("Morning & Rainy Evenings");
        masalaChai.setIngredients(
                "1 cup Water\n"
                        + "1 cup Whole Milk\n"
                        + "2 tsp Assam loose black tea leaves\n"
                        + "2 tsp Sugar (or to taste)\n"
                        + "1 inch Fresh ginger, crushed\n"
                        + "2 Green cardamom pods, lightly crushed\n"
                        + "1 small Cinnamon stick"
        );
        masalaChai.setInstructions(
                "1. Bring 1 cup water to a rolling boil with crushed ginger, cardamom, and cinnamon.\n"
                        + "2. Simmer the spiced water for 2 minutes so the aromatics infuse cleanly.\n"
                        + "3. Add tea leaves and sugar, boiling for another 2 minutes until deep amber.\n"
                        + "4. Pour in 1 cup milk and bring to a gentle rise twice while whisking with a ladle.\n"
                        + "5. Strain through a fine sieve into warm cups and serve immediately."
        );
        masalaChai.setSecretTip("Always crush fresh ginger and cardamom just before boiling instead of using pre-ground powder.");
        masalaChai.setCookingNotes("Reduce sugar by half if pairing with sweet biscuits or besan ladoo.");
        masalaChai.setCalories("110");
        masalaChai.setProtein("3");
        masalaChai.setCarbs("14");
        masalaChai.setFats("4");
        starters.add(masalaChai);

        RecipeEntity kandaPoha = new RecipeEntity(
                "Kanda Batata Poha",
                "Shashank",
                "Breakfast",
                ""
        );
        kandaPoha.setDifficulty("Easy");
        kandaPoha.setPrepTimeMinutes(10);
        kandaPoha.setCookTimeMinutes(12);
        kandaPoha.setServings(2);
        kandaPoha.setOccasion("Quick Weekday Breakfast");
        kandaPoha.setIngredients(
                "2 cups Thick Poha (flattened rice)\n"
                        + "1.5 tbsp Cooking Oil\n"
                        + "1/2 tsp Mustard seeds\n"
                        + "1/4 cup Raw peanuts\n"
                        + "1 medium Onion, finely chopped\n"
                        + "1 small Potato, finely diced\n"
                        + "8 Curry leaves\n"
                        + "1/2 tsp Turmeric powder\n"
                        + "1 tsp Sugar\n"
                        + "1 tbsp Lemon juice\n"
                        + "Salt to taste\n"
                        + "2 tbsp Fresh coriander leaves"
        );
        kandaPoha.setInstructions(
                "1. Rinse poha in a colander under running water for 15 seconds and drain completely.\n"
                        + "2. Toss the damp poha gently with turmeric, salt, and sugar; set aside for 5 minutes.\n"
                        + "3. Heat oil in a kadhai, roast peanuts until crisp, and set them aside.\n"
                        + "4. Temper mustard seeds and curry leaves, then saute diced potatoes until tender.\n"
                        + "5. Add onions and cook until translucent without browning.\n"
                        + "6. Fold in the seasoned poha, cover for 2 minutes on low steam, finish with lemon juice, peanuts, and coriander."
        );
        kandaPoha.setSecretTip("Never soak thick poha in a bowl; a quick rinse in a sieve keeps every flake fluffy and separate.");
        kandaPoha.setCookingNotes("Top with crunchy sev right before serving for authentic street-style texture.");
        kandaPoha.setCalories("260");
        kandaPoha.setProtein("6");
        kandaPoha.setCarbs("44");
        kandaPoha.setFats("7");
        starters.add(kandaPoha);

        RecipeEntity besanLadoo = new RecipeEntity(
                "Festive Besan Ladoo",
                "Nani",
                "Sweets",
                ""
        );
        besanLadoo.setDifficulty("Medium");
        besanLadoo.setPrepTimeMinutes(10);
        besanLadoo.setCookTimeMinutes(30);
        besanLadoo.setServings(6);
        besanLadoo.setOccasion("Diwali & Celebrations");
        besanLadoo.setIngredients(
                "2 cups Coarse Besan (gram flour)\n"
                        + "1/2 cup Pure Ghee\n"
                        + "1 cup Powdered sugar (or boora)\n"
                        + "1/2 tsp Cardamom powder\n"
                        + "2 tbsp Chopped almonds and cashews"
        );
        besanLadoo.setInstructions(
                "1. Heat ghee in a heavy-bottomed kadhai over low flame and add coarse besan.\n"
                        + "2. Roast slowly for 20 to 25 minutes, stirring continuously so it turns golden and nutty without scorching.\n"
                        + "3. Sprinkle 1 tbsp water on the hot mixture for traditional grainy texture, then turn off heat.\n"
                        + "4. Transfer to a wide bowl and cool until just warm to the touch.\n"
                        + "5. Mix in powdered sugar, cardamom powder, and roasted nuts thoroughly.\n"
                        + "6. Shape into smooth, firm ladoos while slightly warm."
        );
        besanLadoo.setSecretTip("Wait until the roasted besan cools to lukewarm before adding sugar; hot besan melts sugar into a sticky paste.");
        besanLadoo.setCookingNotes("Stores well in an airtight steel container for up to 3 weeks.");
        besanLadoo.setCalories("195");
        besanLadoo.setProtein("4");
        besanLadoo.setCarbs("22");
        besanLadoo.setFats("10");
        starters.add(besanLadoo);

        if (LanguageHelper.LANGUAGE_HINDI.equals(languageCode)) {
            applyHindi(starters);
        } else if (LanguageHelper.LANGUAGE_MARATHI.equals(languageCode)) {
            applyMarathi(starters);
        } else if (LanguageHelper.LANGUAGE_CHINESE.equals(languageCode)) {
            applyChinese(starters);
        }
        return starters;
    }

    /** Starter recipes rewritten for Simplified Chinese users (classic home dishes). */
    private static void applyChinese(List<RecipeEntity> starters) {
        RecipeEntity tomatoEgg = starters.get(0);
        tomatoEgg.setName("番茄炒蛋");
        tomatoEgg.setChef("妈妈");
        tomatoEgg.setOccasion("家常下饭菜");
        tomatoEgg.setIngredients(
                "2 个 西红柿（约 400 克）\n"
                        + "3 个 鸡蛋\n"
                        + "2 克 盐\n"
                        + "5 克 白砂糖\n"
                        + "15 毫升 食用油\n"
                        + "1 根 小葱（切葱花，可选）"
        );
        tomatoEgg.setInstructions(
                "1. 西红柿划十字，用开水烫 1 分钟后去皮切块；鸡蛋加一小撮盐打散。\n"
                        + "2. 锅烧热倒油，油温稍高时倒入蛋液，凝固后用铲子大块划散，八成熟立刻盛出。\n"
                        + "3. 锅里留底油，下西红柿中火翻炒至出汁变软。\n"
                        + "4. 加盐和白砂糖调味，糖能中和酸味。\n"
                        + "5. 倒回炒蛋，大火快速翻炒 20-30 秒让蛋吸饱汤汁，撒葱花出锅。"
        );
        tomatoEgg.setSecretTip("炒蛋时油温要热、蛋液凝固就盛出，最后合炒不超过 30 秒，口感最嫩。");
        tomatoEgg.setCookingNotes("西红柿去皮口感更顺滑，切块不要太小以免出太多汤。");
        tomatoEgg.setCalories("220");
        tomatoEgg.setProtein("13");
        tomatoEgg.setCarbs("15");
        tomatoEgg.setFats("13");

        RecipeEntity tremella = starters.get(1);
        tremella.setName("银耳莲子羹");
        tremella.setChef("奶奶");
        tremella.setOccasion("秋日润燥 · 下午茶");
        tremella.setIngredients(
                "半朵 干银耳（约 20 克）\n"
                        + "30 克 莲子\n"
                        + "6 颗 红枣\n"
                        + "20 克 冰糖\n"
                        + "1.5 升 清水\n"
                        + "10 粒 枸杞（可选）"
        );
        tremella.setInstructions(
                "1. 银耳用冷水泡发 2 小时，剪去黄色根部，撕成小朵。\n"
                        + "2. 莲子去芯，红枣洗净去核。\n"
                        + "3. 银耳加清水大火煮开，转小火慢炖 40 分钟至黏稠出胶。\n"
                        + "4. 加入莲子和红枣再炖 15 分钟。\n"
                        + "5. 放冰糖煮化，最后撒枸杞关火，温热或放凉喝都可以。"
        );
        tremella.setSecretTip("银耳要冷水泡发、撕得越碎越容易出胶，全程小火慢炖不要大滚。");
        tremella.setCookingNotes("冰糖按口味增减；用高压锅压 15 分钟可省时。");
        tremella.setCalories("120");
        tremella.setProtein("2");
        tremella.setCarbs("27");
        tremella.setFats("0");

        RecipeEntity scallionNoodles = starters.get(2);
        scallionNoodles.setName("葱油拌面");
        scallionNoodles.setChef("妈妈");
        scallionNoodles.setOccasion("10 分钟快手早餐");
        scallionNoodles.setIngredients(
                "150 克 细面条\n"
                        + "4 根 小葱\n"
                        + "3 汤匙 生抽\n"
                        + "1 汤匙 老抽\n"
                        + "1 茶匙 白砂糖\n"
                        + "30 毫升 食用油\n"
                        + "1 瓣 蒜（切片，可选）"
        );
        scallionNoodles.setInstructions(
                "1. 小葱洗净沥干，切成长段，葱白和葱绿分开。\n"
                        + "2. 冷锅倒油，先下葱白小火慢炸，再下葱绿，炸到微微焦黄酥脆后捞出葱段。\n"
                        + "3. 关火，趁热倒入生抽、老抽和白糖，用余温搅匀成葱油酱。\n"
                        + "4. 面条煮熟捞出，过一遍凉开水沥干。\n"
                        + "5. 淋上葱油酱拌匀，放上焦葱段即可。"
        );
        scallionNoodles.setSecretTip("葱段一定要小火慢炸到微焦再离火，葱油才香而不苦；葱要沥干水，免得炸锅。");
        scallionNoodles.setCookingNotes("葱油酱一次可多做一些，密封冷藏能放一周。");
        scallionNoodles.setCalories("420");
        scallionNoodles.setProtein("11");
        scallionNoodles.setCarbs("62");
        scallionNoodles.setFats("15");

        RecipeEntity fermentedRiceBalls = starters.get(3);
        fermentedRiceBalls.setName("桂花酒酿圆子");
        fermentedRiceBalls.setChef("外婆");
        fermentedRiceBalls.setOccasion("冬至 · 元宵节");
        fermentedRiceBalls.setIngredients(
                "150 克 糯米小圆子\n"
                        + "200 克 酒酿（醪糟）\n"
                        + "500 毫升 清水\n"
                        + "20 克 冰糖\n"
                        + "1 茶匙 干桂花\n"
                        + "1 汤匙 枸杞（可选）"
        );
        fermentedRiceBalls.setInstructions(
                "1. 清水烧开，下入小圆子轻轻推动，煮到全部浮起。\n"
                        + "2. 加入冰糖搅至融化。\n"
                        + "3. 倒入酒酿，保持小火微微加热 1-2 分钟，不要大滚以免酒香散掉。\n"
                        + "4. 撒入干桂花和枸杞，关火焖 1 分钟即可。"
        );
        fermentedRiceBalls.setSecretTip("酒酿最后放、只加热不煮沸，米酒香才留得住。");
        fermentedRiceBalls.setCookingNotes("酒酿本身带甜，冰糖可以先少放，尝过再添。");
        fermentedRiceBalls.setCalories("240");
        fermentedRiceBalls.setProtein("3");
        fermentedRiceBalls.setCarbs("52");
        fermentedRiceBalls.setFats("1");
    }

    private static void applyHindi(List<RecipeEntity> starters) {
        RecipeEntity dal = starters.get(0);
        dal.setName("दादी की दाल तड़का");
        dal.setChef("दादी");
        dal.setOccasion("रोज़ का आरामदायक खाना");
        dal.setIngredients("1 कप तूर दाल\n3 कप पानी\n1/2 छोटा चम्मच हल्दी पाउडर\n2 बड़े चम्मच घी\n1 छोटा चम्मच जीरा\n4 लहसुन की कलियाँ, बारीक कटी हुई\n1 मध्यम प्याज़, बारीक कटा हुआ\n2 मध्यम टमाटर, कटे हुए\n1 छोटा चम्मच कश्मीरी लाल मिर्च पाउडर\n1 चुटकी हींग\nस्वादानुसार नमक\n2 बड़े चम्मच ताज़ा हरा धनिया");
        dal.setInstructions("1. 1 कप तूर दाल अच्छी तरह धोकर 15 मिनट भिगोएँ।\n2. दाल को 3 कप पानी, हल्दी और नमक के साथ 3 सीटी तक प्रेशर कुक करें।\n3. पकी दाल को हल्के से फेंटकर मलाईदार बनाएँ और धीमी आँच पर गर्म रखें।\n4. छोटे तड़का पैन में 2 बड़े चम्मच घी गर्म करके जीरा और हींग चटकाएँ।\n5. कटा लहसुन और प्याज़ डालकर सुनहरा भूनें।\n6. टमाटर और लाल मिर्च पाउडर मिलाकर घी अलग होने तक पकाएँ।\n7. गरम तड़का दाल पर डालें, हरा धनिया सजाएँ और उबले चावल के साथ गरम परोसें।");
        dal.setSecretTip("परोसने से ठीक पहले हथेलियों के बीच मसलकर एक चुटकी कसूरी मेथी डालें।");
        dal.setCookingNotes("दाल गाढ़ी हो जाए तो 1/2 कप गर्म पानी मिलाएँ।");

        RecipeEntity chai = starters.get(1);
        chai.setName("कड़क मसाला चाय");
        chai.setChef("माँ");
        chai.setOccasion("सुबह और बारिश की शाम");
        chai.setIngredients("1 कप पानी\n1 कप फुल क्रीम दूध\n2 छोटे चम्मच असम की खुली काली चाय पत्ती\n2 छोटे चम्मच चीनी (या स्वादानुसार)\n1 इंच ताज़ा अदरक, कुचला हुआ\n2 हरी इलायची, हल्की कुचली हुई\n1 छोटा दालचीनी का टुकड़ा");
        chai.setInstructions("1. कुचले अदरक, इलायची और दालचीनी के साथ 1 कप पानी उबालें।\n2. मसालेदार पानी को 2 मिनट धीमी आँच पर पकाएँ।\n3. चाय पत्ती और चीनी डालकर गहरा रंग आने तक 2 मिनट और उबालें।\n4. 1 कप दूध डालकर दो बार हल्का उबाल आने दें।\n5. छलनी से छानकर गर्म कपों में तुरंत परोसें।");
        chai.setSecretTip("पिसे मसाले की जगह उबालने से ठीक पहले ताज़ा अदरक और इलायची कूटें।");
        chai.setCookingNotes("नमकीन बिस्कुट या बेसन लड्डू के साथ चीनी आधी कर दें।");

        RecipeEntity poha = starters.get(2);
        poha.setName("कांदा बटाटा पोहा");
        poha.setOccasion("झटपट सप्ताह के दिन का नाश्ता");
        poha.setIngredients("2 कप मोटा पोहा (चिवड़ा)\n1.5 बड़े चम्मच तेल\n1/2 छोटा चम्मच राई\n1/4 कप कच्ची मूंगफली\n1 मध्यम प्याज़, बारीक कटा हुआ\n1 छोटा आलू, बारीक कटा हुआ\n8 करी पत्ते\n1/2 छोटा चम्मच हल्दी पाउडर\n1 छोटा चम्मच चीनी\n1 बड़ा चम्मच नींबू का रस\nस्वादानुसार नमक\n2 बड़े चम्मच ताज़ा हरा धनिया");
        poha.setInstructions("1. पोहा छलनी में 15 सेकंड बहते पानी के नीचे धोकर पूरी तरह निथारें।\n2. नम पोहे में हल्दी, नमक और चीनी हल्के से मिलाकर 5 मिनट रखें।\n3. कड़ाही में तेल गर्म करके मूंगफली कुरकुरी भूनकर अलग रखें।\n4. राई और करी पत्ता तड़काकर आलू नरम होने तक भूनें।\n5. प्याज़ डालकर बिना भूरा किए पारदर्शी होने तक पकाएँ।\n6. मसालेदार पोहा मिलाएँ, धीमी भाप पर 2 मिनट ढकें, नींबू रस, मूंगफली और हरा धनिया डालकर परोसें।");
        poha.setSecretTip("मोटा पोहा कटोरे में कभी न भिगोएँ; छलनी में झटपट धोने से हर दाना खिला रहता है।");
        poha.setCookingNotes("परोसने से ठीक पहले ऊपर से कुरकुरी सेव डालें।");

        RecipeEntity ladoo = starters.get(3);
        ladoo.setName("त्योहार वाले बेसन लड्डू");
        ladoo.setChef("नानी");
        ladoo.setOccasion("दीवाली और उत्सव");
        ladoo.setIngredients("2 कप दरदरा बेसन\n1/2 कप शुद्ध घी\n1 कप पिसी चीनी (या बूरा)\n1/2 छोटा चम्मच इलायची पाउडर\n2 बड़े चम्मच कटे बादाम और काजू");
        ladoo.setInstructions("1. भारी तले की कड़ाही में धीमी आँच पर घी गर्म करके दरदरा बेसन डालें।\n2. 20 से 25 मिनट लगातार चलाते हुए धीरे भूनें, जब तक सुनहरा और सुगंधित न हो जाए।\n3. पारंपरिक दानेदार बनावट के लिए गर्म मिश्रण पर 1 बड़ा चम्मच पानी छिड़ककर आँच बंद करें।\n4. चौड़े कटोरे में निकालकर हल्का गर्म रहने तक ठंडा करें।\n5. पिसी चीनी, इलायची पाउडर और भुने मेवे अच्छी तरह मिलाएँ।\n6. हल्का गर्म रहते हुए चिकने, कड़े लड्डू बनाएँ।");
        ladoo.setSecretTip("चीनी डालने से पहले भुना बेसन गुनगुना ठंडा करें; गर्म बेसन चीनी पिघलाकर चिपचिपा कर देता है।");
        ladoo.setCookingNotes("हवाबंद स्टील डिब्बे में 3 सप्ताह तक ठीक रहते हैं।");
    }

    private static void applyMarathi(List<RecipeEntity> starters) {
        RecipeEntity dal = starters.get(0);
        dal.setName("आजीची फोडणीची डाळ");
        dal.setChef("आजी");
        dal.setOccasion("दररोजचे साधे जेवण");
        dal.setIngredients("1 कप तूर डाळ\n3 कप पाणी\n1/2 चमचा हळद\n2 मोठे चमचे तूप\n1 चमचा जिरे\n4 लसूण पाकळ्या, बारीक चिरलेल्या\n1 मध्यम कांदा, बारीक चिरलेला\n2 मध्यम टोमॅटो, चिरलेले\n1 चमचा काश्मिरी लाल तिखट\n1 चिमूट हिंग\nचवीनुसार मीठ\n2 मोठे चमचे ताजी कोथिंबीर");
        dal.setInstructions("1. 1 कप तूर डाळ स्वच्छ धुऊन 15 मिनिटे भिजवा.\n2. डाळीत 3 कप पाणी, हळद आणि मीठ घालून कुकरमध्ये 3 शिट्ट्या घ्या.\n3. शिजलेली डाळ हलकी घोटून मंद आचेवर गरम ठेवा.\n4. छोट्या कढईत 2 मोठे चमचे तूप गरम करून जिरे आणि हिंगाची फोडणी द्या.\n5. चिरलेला लसूण आणि कांदा सोनेरी रंगावर परतून घ्या.\n6. टोमॅटो आणि लाल तिखट घालून तूप सुटेपर्यंत शिजवा.\n7. गरम फोडणी डाळीवर ओता, कोथिंबीर घाला आणि वाफाळलेल्या भातासोबत सर्व्ह करा.");
        dal.setSecretTip("वाढण्यापूर्वी अगदी शेवटी हातावर चोळून चिमूटभर कसुरी मेथी घाला.");
        dal.setCookingNotes("डाळ घट्ट झाल्यास 1/2 कप कोमट पाणी घाला.");

        RecipeEntity chai = starters.get(1);
        chai.setName("कडक मसाला चहा");
        chai.setChef("आई");
        chai.setOccasion("सकाळ आणि पावसाळी संध्याकाळ");
        chai.setIngredients("1 कप पाणी\n1 कप दूध\n2 चमचे आसाम चहा पावडर\n2 चमचे साखर\n1 इंच ताजे आले, ठेचलेले\n2 हिरव्या वेलची, ठेचलेल्या\n1 छोटा तुकडा दालचिनी");
        chai.setInstructions("1. 1 कप पाण्यात ठेचलेले आले, वेलची आणि दालचिनी घालून उकळवा.\n2. मसाल्यांचा सुगंध येण्यासाठी 2 मिनिटे मंद आचेवर उकळू द्या.\n3. चहा पावडर आणि साखर घालून गडद रंग येईपर्यंत 2 मिनिटे उकळा.\n4. 1 कप दूध घालून पळीने ढवळत दोन वेळा उकळी आणा.\n5. बारीक गाळणीने गाळून गरमागरम कपांत लगेच सर्व्ह करा.");
        chai.setSecretTip("पूड वापरण्याऐवजी उकळण्यापूर्वी ताजे आले आणि वेलची ठेचून घाला.");
        chai.setCookingNotes("खारी किंवा बेसन लाडू सोबत घेतल्यास साखर अर्धी ठेवा.");

        RecipeEntity poha = starters.get(2);
        poha.setName("कांदा बटाटा पोहे");
        poha.setOccasion("झटपट सकाळचा नाश्ता");
        poha.setIngredients("2 कप जाड पोहे\n1.5 मोठे चमचे तेल\n1/2 चमचा मोहरी\n1/4 कप कच्चे शेंगदाणे\n1 मध्यम कांदा, बारीक चिरलेला\n1 छोटा बटाटा, बारीक चिरलेला\n8 कढीपत्त्याची पाने\n1/2 चमचा हळद\n1 चमचा साखर\n1 मोठा चमचा लिंबाचा रस\nचवीनुसार मीठ\n2 मोठे चमचे कोथिंबीर");
        poha.setInstructions("1. चाळणीत पोहे 15 सेकंद पाण्याखाली धुऊन पूर्ण निथळून घ्या.\n2. ओल्या पोह्यांमध्ये हळद, मीठ आणि साखर हलकेच मिसळून 5 मिनिटे ठेवा.\n3. कढईत तेल गरम करून शेंगदाणे कुरकुरीत तळून बाजूला काढा.\n4. मोहरी आणि कढीपत्त्याची फोडणी देऊन बटाटा मऊ होईपर्यंत परता.\n5. कांदा घालून तपकिरी न करता पारदर्शक होईपर्यंत शिजवा.\n6. पोहे मिसळा, झाकण ठेवून 2 मिनिटे वाफ आणा, लिंबू रस, शेंगदाणे आणि कोथिंबीर घालून सर्व्ह करा.");
        poha.setSecretTip("जाड पोहे भांड्यात कधीही भिजवू नका; चाळणीत पटकन धुतल्याने दाणा न दाणा सुटा राहतो.");
        poha.setCookingNotes("सर्व्ह करण्यापूर्वी वरून कुरकुरीत शेव घाला.");

        RecipeEntity ladoo = starters.get(3);
        ladoo.setName("सणासुदीचे बेसन लाडू");
        ladoo.setChef("आजी");
        ladoo.setOccasion("दिवाळी आणि सण");
        ladoo.setIngredients("2 कप रवाळ बेसन\n1/2 कप शुद्ध तूप\n1 कप पिठीसाखर\n1/2 चमचा वेलची पूड\n2 मोठे चमचे चिरलेले बदाम आणि काजू");
        ladoo.setInstructions("1. जाड बुडाच्या कढईत मंद आचेवर तूप गरम करून बेसन घाला.\n2. 20 ते 25 मिनिटे सतत ढवळत खमंग आणि सोनेरी होईपर्यंत भाजा.\n3. दाणेदार चवीसाठी गरम मिश्रणावर 1 मोठा चमचा पाण्याचा हबका मारून गॅस बंद करा.\n4. मोठ्या ताटात काढून कोमट होईपर्यंत थंड करा.\n5. पिठीसाखर, वेलची पूड आणि तळलेला सुकामेवा नीट मिसळा.\n6. मिश्रण कोमट असतानाच गोल व घट्ट लाडू वळा.");
        ladoo.setSecretTip("साखर घालण्यापूर्वी भाजलेले बेसन कोमट होऊ द्या; गरम बेसनात साखर विरघळून मिश्रण चिकट होते.");
        ladoo.setCookingNotes("हवाबंद स्टीलच्या डब्यात 3 आठवडे चांगले टिकतात.");
    }
}
