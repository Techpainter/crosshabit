package app.habittracker

// Automatisch gegenereerd (NL uit de oude app, EN vertaald). Standaardinhoud met vaste sleutels.

class StdHabit(val key: String, val emoji: String, val name: Tr, val hint: Tr, val categoryKey: String)
class StdPerson(val key: String, val emoji: String, val name: String, val about: Tr, val lines: List<Pair<String, Tr>>, val habitKeys: List<String>)

val STD_CATEGORIES: List<Pair<String, Tr>> = listOf("work" to Tr("c_work"), "holiday" to Tr("c_holiday"), "leisure" to Tr("c_free_time"))

val STD_HABITS: List<StdHabit> = listOf(
    StdHabit("w01", "💻", Tr("c_start_with_your_most_important_task"), Tr("c_before_you_open_your_email"), "work"),
    StdHabit("w02", "⏸️", Tr("c_take_a_short_break_every_hour"), Tr("c_stand_up_stretch_look_outside"), "work"),
    StdHabit("w03", "📥", Tr("c_tidy_your_inbox"), Tr("c_fifteen_minutes_is_enough"), "work"),
    StdHabit("w04", "📝", Tr("c_plan_tomorrow_before_you_stop"), Tr("c_three_things_on_a_note"), "work"),
    StdHabit("w05", "🍱", Tr("c_have_lunch_away_from_your_desk"), Tr("c_a_real_break_for_a_moment"), "work"),
    StdHabit("w06", "🔕", Tr("c_work_for_an_hour_without_notifications"), Tr("c_switch_them_off_for_a_while"), "work"),
    StdHabit("v01", "📸", Tr("c_take_one_nice_photo_a_day"), Tr("c_look_around_carefully_first"), "holiday"),
    StdHabit("v02", "🗺️", Tr("c_discover_a_new_place"), Tr("c_a_street_a_path_or_a"), "holiday"),
    StdHabit("v03", "📔", Tr("c_write_a_few_lines_in_a"), Tr("c_what_do_you_want_to_remember"), "holiday"),
    StdHabit("v04", "🌊", Tr("c_spend_some_time_by_the_water"), Tr("c_sea_lake_or_river"), "holiday"),
    StdHabit("v05", "🛌", Tr("c_sleep_in_without_an_alarm"), Tr("c_you_re_on_holiday"), "holiday"),
    StdHabit("v06", "📴", Tr("c_a_morning_without_your_phone"), Tr("c_leave_it_in_your_room"), "holiday"),
    StdHabit("s01", "🧘", Tr("c_do_a_calm_yoga_session"), Tr("c_gently_and_at_your_own_pace"), "leisure"),
    StdHabit("s02", "♨️", Tr("c_lie_under_your_infrared_blanket"), Tr("c_plan_it_into_your_day_or"), "leisure"),
    StdHabit("s03", "📚", Tr("c_read_a_book"), Tr("c_a_few_pages_on_the_sofa"), "leisure"),
    StdHabit("s04", "🛁", Tr("c_take_a_warm_bath"), Tr("c_no_hurry_and_no_phone"), "leisure"),
    StdHabit("s05", "🌬️", Tr("c_breathe_calmly_for_5_minutes"), Tr("c_slowly_in_and_out"), "leisure"),
    StdHabit("s06", "😌", Tr("c_take_a_power_nap"), Tr("c_twenty_minutes_with_your_eyes_closed"), "leisure"),
    StdHabit("s07", "🍵", Tr("c_drink_a_cup_of_tea_without"), Tr("c_just_sit_and_taste_for_a"), "leisure"),
    StdHabit("s08", "🎧", Tr("c_listen_to_music_or_an_audiobook"), Tr("c_lying_down_with_your_eyes_closed"), "leisure"),
    StdHabit("s09", "🕯️", Tr("c_do_a_calm_evening_ritual"), Tr("c_softer_light_screens_off_the_same"), "leisure"),
    StdHabit("s10", "🚫", Tr("c_cancel_something_that_is_too_much"), Tr("c_keeping_space_is_part_of_looking"), "leisure"),
    StdHabit("s11", "💌", Tr("c_send_someone_a_kind_message"), Tr("c_a_compliment_or_thinking_of_you"), "leisure"),
    StdHabit("s12", "🤝", Tr("c_do_something_nice_for_someone"), Tr("c_a_small_gesture_for_no_reason"), "leisure"),
    StdHabit("s13", "📞", Tr("c_call_someone_you_miss"), Tr("c_five_minutes_is_enough"), "leisure"),
    StdHabit("s14", "🙏", Tr("c_thank_someone"), Tr("c_say_why_it_helped_you"), "leisure"),
    StdHabit("s15", "🪴", Tr("c_water_the_plants"), Tr("c_check_which_ones_are_thirsty"), "leisure"),
    StdHabit("s16", "🧹", Tr("c_tidy_one_corner"), Tr("c_starting_small_counts_too"), "leisure"),
    StdHabit("s17", "🛏️", Tr("c_make_your_bed"), Tr("c_a_calm_start_to_the_day"), "leisure"),
    StdHabit("s18", "🍲", Tr("c_try_a_new_dish"), Tr("c_a_new_recipe_every_week_or"), "leisure"),
    StdHabit("s19", "🥗", Tr("c_eat_something_green"), Tr("c_at_lunch_or_dinner"), "leisure"),
    StdHabit("s20", "💧", Tr("c_drink_enough_water"), Tr("c_a_glass_with_every_meal"), "leisure"),
    StdHabit("s21", "🚶", Tr("c_walk_outside_for_20_minutes"), Tr("c_without_your_phone_in_your_hand"), "leisure"),
    StdHabit("s22", "🙆", Tr("c_stretch_for_5_minutes"), Tr("c_neck_shoulders_and_back"), "leisure"),
    StdHabit("s23", "😴", Tr("c_go_to_bed_on_time"), Tr("c_choose_a_fixed_time"), "leisure"),
    StdHabit("s24", "📖", Tr("c_read_10_pages"), Tr("c_paper_or_screen_it_doesn_t"), "leisure"),
    StdHabit("s25", "📓", Tr("c_write_down_what_you_re_grateful"), Tr("c_three_things_briefly"), "leisure"),
    StdHabit("s26", "📵", Tr("c_an_hour_without_your_phone"), Tr("c_leave_it_in_another_room"), "leisure"),
    StdHabit("s27", "🎬", Tr("c_watch_a_film_or_an_episode"), Tr("c_pick_something_you_really_feel_like"), "leisure"),
    StdHabit("s28", "🎮", Tr("c_play_a_game"), Tr("c_without_guilt_it_s_there_for"), "leisure"),
    StdHabit("s29", "✍️", Tr("c_write_something"), Tr("c_a_diary_page_a_short_story"), "leisure"),
    StdHabit("s30", "🧩", Tr("c_do_a_puzzle"), Tr("c_one_piece_at_a_time_is"), "leisure"),
    StdHabit("s31", "🎲", Tr("c_play_a_board_game_with_someone"), Tr("c_or_a_card_game_or_an"), "leisure"),
    StdHabit("s32", "🎵", Tr("c_listen_to_a_whole_album"), Tr("c_from_start_to_finish_doing_nothing"), "leisure"),
    StdHabit("s33", "🎙️", Tr("c_listen_to_a_podcast"), Tr("c_about_something_you_re_curious_about"), "leisure"),
    StdHabit("s34", "🎨", Tr("c_colour_or_craft_something"), Tr("c_it_doesn_t_have_to_be"), "leisure"),
    StdHabit("s35", "🖍️", Tr("c_sketch_something_small"), Tr("c_a_cup_a_plant_a_hand"), "leisure"),
    StdHabit("s36", "🎸", Tr("c_practise_music_for_15_minutes"), Tr("c_a_little_every_day"), "leisure"),
    StdHabit("s37", "🌍", Tr("c_learn_five_new_words"), Tr("c_in_a_language_you_want_to"), "leisure"),
    StdHabit("p.franklin.1", "🎯", Tr("c_choose_one_good_intention_every_morning"), Tr("c_put_your_goal_for_the_day"), "work"),
    StdHabit("p.franklin.5", "🦉", Tr("c_read_something_that_expands_your_knowledge"), Tr("c_i_want_to_grow_a_little"), "leisure"),
    StdHabit("p.franklin.6", "🧾", Tr("c_keep_track_of_your_income_and"), Tr("c_being_frugal_gives_me_peace_of"), "work"),
    StdHabit("p.franklin.3", "🗂️", Tr("c_put_everything_in_its_place_in"), Tr("c_a_tidy_start_to_tomorrow"), "leisure"),
    StdHabit("p.franklin.2", "🌇", Tr("c_look_back_on_your_day_in"), Tr("c_what_went_well_and_what_will"), "leisure"),
    StdHabit("p.franklin.4", "🕙", Tr("c_go_to_bed_at_22_00"), Tr("c_a_fixed_time_keeps_your_rhythm"), "leisure"),
    StdHabit("p.darwin.1", "⏱️", Tr("c_work_in_blocks_of_90_minutes"), Tr("c_then_a_break_then_the_next"), "work"),
    StdHabit("p.darwin.2", "🔄", Tr("c_walk_the_same_loop_every_day"), Tr("c_preferably_at_the_same_time"), "leisure"),
    StdHabit("p.darwin.3", "🛋️", Tr("c_rest_in_the_afternoon"), Tr("c_after_a_rest_i_can_work"), "leisure"),
    StdHabit("p.darwin.4", "♟️", Tr("c_play_a_game_in_the_evening"), Tr("c_a_calm_end_to_the_day"), "leisure"),
    StdHabit("p.kant.1", "⏰", Tr("c_get_up_at_the_same_time"), Tr("c_same_time_weekends_too"), "leisure"),
    StdHabit("p.kant.2", "🌞", Tr("c_start_the_day_with_tea"), Tr("c_calm_first_then_work"), "leisure"),
    StdHabit("p.kant.3", "🕰️", Tr("c_walk_at_a_fixed_time_every"), Tr("c_even_when_the_weather_is_bad"), "leisure"),
    StdHabit("p.murakami.1", "🖋️", Tr("c_write_first_thing_in_the_morning"), Tr("c_before_the_day_distracts_you"), "work"),
    StdHabit("p.murakami.2", "🏃", Tr("c_go_running_or_swimming"), Tr("c_every_day_at_a_calm_pace"), "leisure"),
    StdHabit("p.murakami.3", "📻", Tr("c_listen_to_music_in_the_afternoon"), Tr("c_without_doing_anything_else"), "leisure"),
    StdHabit("p.murakami.5", "📗", Tr("c_read_a_few_pages_of_literature"), Tr("c_good_books_keep_my_own_stories"), "leisure"),
    StdHabit("p.murakami.4", "🕘", Tr("c_go_to_bed_at_21_00"), Tr("c_getting_up_early_starts_in_the"), "leisure"),
    StdHabit("p.beethoven.1", "☕", Tr("c_make_your_morning_coffee_mindfully"), Tr("c_one_calm_ritual_to_start"), "leisure"),
    StdHabit("p.beethoven.4", "🎼", Tr("c_start_composing_early"), Tr("c_i_capture_my_best_ideas_while"), "work"),
    StdHabit("p.beethoven.3", "💡", Tr("c_write_ideas_down_straight_away_2"), Tr("c_that_way_you_don_t_lose"), "leisure"),
    StdHabit("p.beethoven.5", "🎹", Tr("c_play_the_piano_and_practise_your"), Tr("c_at_the_keyboard_i_discover_what"), "work"),
    StdHabit("p.beethoven.6", "🎶", Tr("c_study_a_musical_score"), Tr("c_i_learn_my_craft_from_the"), "work"),
    StdHabit("p.beethoven.2", "🗒️", Tr("c_take_a_long_walk_with_a"), Tr("c_write_ideas_down_straight_away"), "leisure"),
    StdHabit("p.beethoven.7", "👂", Tr("c_listen_closely_to_a_piece_of"), Tr("c_listening_closely_sharpens_my_ear_for"), "leisure"),
    StdHabit("p.vangogh.3", "🌅", Tr("c_work_in_the_morning_light"), Tr("c_the_best_light_comes_early"), "work"),
    StdHabit("p.vangogh.1", "🖌️", Tr("c_paint_or_sketch_outside_every_day"), Tr("c_look_closely_and_don_t_make"), "leisure"),
    StdHabit("p.vangogh.4", "📕", Tr("c_carry_a_small_sketchbook_with_you"), Tr("c_i_write_impressions_down_before_they"), "leisure"),
    StdHabit("p.vangogh.5", "👁️", Tr("c_paint_from_direct_observation"), Tr("c_i_paint_what_i_truly_see"), "work"),
    StdHabit("p.vangogh.6", "🖊️", Tr("c_make_preparatory_studies_for_a_painting"), Tr("c_first_work_it_out_then_start"), "work"),
    StdHabit("p.vangogh.7", "🌈", Tr("c_notice_the_colours_around_you_mindfully"), Tr("c_seeing_ordinary_colours_as_if_for"), "leisure"),
    StdHabit("p.vangogh.8", "🏛️", Tr("c_study_the_work_of_other_artists"), Tr("c_i_always_learn_something_new_from"), "leisure"),
    StdHabit("p.vangogh.9", "🌾", Tr("c_draw_people_or_landscapes"), Tr("c_i_capture_everyday_life_the_way"), "leisure"),
    StdHabit("p.vangogh.10", "🧐", Tr("c_review_your_work_and_note_what"), Tr("c_even_when_my_work_falls_short"), "work"),
    StdHabit("p.vangogh.2", "✉️", Tr("c_write_a_real_letter_in_the"), Tr("c_to_someone_you_like_to_talk"), "leisure"),
    StdHabit("p.vangogh.11", "💞", Tr("c_write_or_draw_what_moved_you"), Tr("c_what_moves_me_i_turn_into"), "leisure"),
    StdHabit("p.vangogh.12", "🌠", Tr("c_save_a_special_idea_for_your"), Tr("c_i_keep_my_best_ideas_for"), "leisure"),
    StdHabit("p.monet.1", "🌿", Tr("c_tend_your_garden_or_plants_every"), Tr("c_a_few_minutes_is_enough"), "leisure"),
    StdHabit("p.monet.4", "🌷", Tr("c_walk_through_your_garden_and_notice"), Tr("c_small_changes_in_my_garden_give"), "leisure"),
    StdHabit("p.monet.2", "👀", Tr("c_look_at_the_light_mindfully_every"), Tr("c_step_outside_for_a_moment_and"), "leisure"),
    StdHabit("p.monet.5", "🏞️", Tr("c_paint_or_sketch_outdoors"), Tr("c_i_paint_nature_on_the_spot"), "leisure"),
    StdHabit("p.monet.3", "🖼️", Tr("c_work_on_one_subject_at_different"), Tr("c_same_place_different_light"), "leisure"),
    StdHabit("p.monet.6", "💐", Tr("c_make_study_sketches_of_flowers_and"), Tr("c_i_catch_fleeting_impressions_quickly_and"), "leisure"),
    StdHabit("p.monet.7", "🪞", Tr("c_observe_reflections_in_water"), Tr("c_water_is_tricky_but_i_m"), "leisure"),
    StdHabit("p.monet.8", "🎞️", Tr("c_compare_several_paintings_of_the_same"), Tr("c_one_subject_and_yet_a_different"), "work"),
    StdHabit("p.monet.9", "⏳", Tr("c_keep_working_on_unfinished_paintings"), Tr("c_i_develop_my_observations_further_without"), "work"),
    StdHabit("p.monet.10", "🍂", Tr("c_notice_how_your_garden_changes_through"), Tr("c_i_keep_seeing_the_colours_and"), "leisure"),
    StdHabit("p.monet.11", "🪟", Tr("c_look_at_your_paintings_side_by"), Tr("c_differences_in_light_and_mood_become"), "leisure"),
    StdHabit("p.monet.12", "🤔", Tr("c_decide_which_subject_you_want_to"), Tr("c_my_curiosity_leads_me_to_new"), "leisure"),
    StdHabit("p.davinci.1", "📒", Tr("c_always_carry_a_notebook"), Tr("c_draw_and_write_what_you_notice"), "leisure"),
    StdHabit("p.davinci.3", "❓", Tr("c_make_a_list_of_questions_to"), Tr("c_one_new_question_every_day"), "work"),
    StdHabit("p.davinci.2", "🔎", Tr("c_look_at_something_in_nature_for"), Tr("c_a_leaf_water_a_bird"), "leisure"),
    StdHabit("p.davinci.4", "✒️", Tr("c_sketch_an_object_or_a_mechanism"), Tr("c_drawing_helps_me_understand_how_things"), "work"),
    StdHabit("p.davinci.5", "🔩", Tr("c_find_out_how_an_everyday_object"), Tr("c_form_function_and_movement_belong_together"), "work"),
    StdHabit("p.davinci.6", "🦴", Tr("c_make_an_anatomical_sketch"), Tr("c_i_want_to_know_exactly_how"), "work"),
    StdHabit("p.davinci.7", "🪶", Tr("c_study_the_movement_of_water_air"), Tr("c_by_looking_closely_i_find_the"), "leisure"),
    StdHabit("p.davinci.8", "🧪", Tr("c_experiment_with_a_new_technique_or"), Tr("c_with_every_new_material_i_discover"), "work"),
    StdHabit("p.davinci.9", "🛠️", Tr("c_investigate_a_technical_problem"), Tr("c_i_unravel_difficult_problems_step_by"), "work"),
    StdHabit("p.davinci.10", "🧭", Tr("c_learn_something_outside_your_own_field"), Tr("c_knowledge_from_different_fields_brings_me"), "leisure"),
    StdHabit("p.davinci.11", "🗃️", Tr("c_build_a_collection_of_interesting_drawings"), Tr("c_i_keep_my_drawings_and_observations"), "work"),
    StdHabit("p.davinci.12", "🔖", Tr("c_sort_your_loose_notes_by_subject"), Tr("c_i_bring_my_discoveries_together_into"), "work"),
    StdHabit("p.davinci.13", "📜", Tr("c_read_a_scientific_or_philosophical_text"), Tr("c_depth_and_curiosity_keep_each_other"), "leisure"),
    StdHabit("p.einstein.5", "❔", Tr("c_think_about_an_unanswered_question"), Tr("c_i_keep_my_sense_of_wonder"), "work"),
    StdHabit("p.einstein.6", "🙃", Tr("c_question_an_idea_everyone_takes_for"), Tr("c_i_take_nothing_for_granted_i"), "work"),
    StdHabit("p.einstein.7", "📰", Tr("c_read_something_about_science_or_philosophy"), Tr("c_new_ideas_keep_my_thinking_moving"), "leisure"),
    StdHabit("p.einstein.8", "🧗", Tr("c_work_on_a_complex_problem"), Tr("c_my_curiosity_takes_me_beyond_the"), "work"),
    StdHabit("p.einstein.9", "🌌", Tr("c_do_a_thought_experiment"), Tr("c_with_thought_experiments_i_explore_what"), "work"),
    StdHabit("p.einstein.3", "💭", Tr("c_walk_to_think"), Tr("c_take_a_question_along_with_you"), "leisure"),
    StdHabit("p.einstein.10", "🗣️", Tr("c_make_time_for_a_conversation_about"), Tr("c_i_love_talking_about_big_questions"), "leisure"),
    StdHabit("p.einstein.11", "⛵", Tr("c_go_sailing_whenever_the_chance_arises"), Tr("c_on_the_water_i_feel_free"), "leisure"),
    StdHabit("p.einstein.4", "🪁", Tr("c_make_time_for_a_hobby_without"), Tr("c_just_for_fun"), "leisure"),
    StdHabit("p.einstein.12", "🧲", Tr("c_reflect_on_a_phenomenon_in_physics"), Tr("c_behind_complex_phenomena_there_are_often"), "work"),
    StdHabit("p.einstein.2", "🎻", Tr("c_make_music_every_day"), Tr("c_a_quarter_of_an_hour_is"), "leisure"),
    StdHabit("p.einstein.13", "👥", Tr("c_exchange_thoughts_with_friends_or_colleagues"), Tr("c_other_perspectives_from_friends_and_colleagues"), "leisure"),
    StdHabit("p.einstein.1", "🌛", Tr("c_get_plenty_of_sleep"), Tr("c_going_to_bed_early_is_smart"), "leisure"),
    StdHabit("p.gandhi.1", "🕊️", Tr("c_start_the_day_with_a_moment"), Tr("c_before_your_phone_before_the_news"), "leisure"),
    StdHabit("p.gandhi.2", "🧶", Tr("c_do_something_with_your_hands_every"), Tr("c_spinning_knitting_or_repairing_something"), "leisure"),
    StdHabit("p.gandhi.4", "🌄", Tr("c_walk_every_morning"), Tr("c_a_calm_start"), "leisure"),
    StdHabit("p.gandhi.5", "🍚", Tr("c_help_out_with_practical_work_in"), Tr("c_no_work_is_too_humble_to"), "leisure"),
    StdHabit("p.gandhi.3", "🤫", Tr("c_keep_an_hour_or_a_day"), Tr("c_no_talking_no_screens"), "leisure"),
    StdHabit("p.gandhi.6", "🧵", Tr("c_spin_cotton_mindfully"), Tr("c_the_spinning_wheel_brings_me_calm"), "work"),
    StdHabit("p.gandhi.7", "🦶", Tr("c_take_a_short_evening_walk"), Tr("c_on_a_short_walk_i_let"), "leisure"),
    StdHabit("p.tesla.1", "🧠", Tr("c_think_everything_through_in_your_head"), Tr("c_picture_it_before_you_begin"), "work"),
    StdHabit("p.tesla.4", "📎", Tr("c_note_down_technical_ideas_and_insights"), Tr("c_i_capture_flashes_of_insight_and"), "work"),
    StdHabit("p.tesla.5", "🔧", Tr("c_think_about_how_a_machine_could"), Tr("c_i_solve_technical_problems_with_as"), "work"),
    StdHabit("p.tesla.6", "🔬", Tr("c_focus_your_attention_on_one_technical"), Tr("c_getting_to_the_bottom_of_one"), "work"),
    StdHabit("p.tesla.7", "📐", Tr("c_make_a_technical_sketch_of_a"), Tr("c_i_translate_my_thoughts_into_clear"), "work"),
    StdHabit("p.tesla.8", "🔌", Tr("c_explore_how_an_electrical_or_mechanical"), Tr("c_behind_every_machine_lies_a_physical"), "work"),
    StdHabit("p.tesla.9", "⚗️", Tr("c_experiment_with_a_small_technical_idea"), Tr("c_small_experiments_turn_my_curiosity_into"), "work"),
    StdHabit("p.tesla.10", "✅", Tr("c_check_your_calculations_and_technical_drawings"), Tr("c_i_find_mistakes_before_they_affect"), "work"),
    StdHabit("p.tesla.11", "🛰️", Tr("c_study_a_new_technical_or_scientific"), Tr("c_new_knowledge_can_take_my_inventions"), "work"),
    StdHabit("p.tesla.2", "🐦", Tr("c_feed_the_birds_in_the_park"), Tr("c_a_quarter_of_an_hour_outside"), "leisure"),
    StdHabit("p.tesla.3", "🌆", Tr("c_take_a_long_evening_walk"), Tr("c_to_clear_your_head"), "leisure"),
    StdHabit("p.tesla.12", "🍃", Tr("c_calmly_reflect_on_an_unsolved_problem"), Tr("c_without_always_doing_something_i_let"), "leisure"),
    StdHabit("p.tesla.13", "📌", Tr("c_write_down_where_to_pick_up"), Tr("c_a_clear_note_helps_me_carry"), "work"),
    StdHabit("p.armstrong.1", "📋", Tr("c_make_a_checklist_for_important_tasks"), Tr("c_that_way_you_don_t_forget"), "work"),
    StdHabit("p.armstrong.4", "🧰", Tr("c_check_your_equipment_before_you_start"), Tr("c_good_preparation_prevents_needless_mistakes"), "work"),
    StdHabit("p.armstrong.5", "✈️", Tr("c_study_the_flight_plan_and_procedures"), Tr("c_i_understand_every_step_before_i"), "work"),
    StdHabit("p.armstrong.6", "🏋️", Tr("c_do_physical_exercise_to_stay_fit"), Tr("c_my_body_has_to_be_ready"), "leisure"),
    StdHabit("p.armstrong.2", "🔁", Tr("c_practise_the_hardest_part_again_and"), Tr("c_repetition_makes_you_calm"), "work"),
    StdHabit("p.armstrong.7", "🕹️", Tr("c_practise_a_flight_scenario_in_the"), Tr("c_i_want_to_be_ready_even"), "work"),
    StdHabit("p.armstrong.8", "🎛️", Tr("c_study_the_technology_behind_your_instruments"), Tr("c_routine_alone_isn_t_enough_i"), "work"),
    StdHabit("p.armstrong.9", "🔂", Tr("c_repeat_procedures_until_they_feel_familiar"), Tr("c_even_under_pressure_i_act_carefully"), "work"),
    StdHabit("p.armstrong.10", "📡", Tr("c_go_over_the_flight_plan_with"), Tr("c_everyone_must_know_what_is_expected"), "work"),
    StdHabit("p.armstrong.11", "💬", Tr("c_afterwards_discuss_what_went_well_and"), Tr("c_i_learn_from_every_experience_so"), "work"),
    StdHabit("p.armstrong.12", "📘", Tr("c_write_down_important_lessons_from_your"), Tr("c_i_keep_valuable_lessons_for_the"), "work"),
    StdHabit("p.armstrong.3", "🎓", Tr("c_study_your_field_in_the_evening"), Tr("c_a_quarter_of_an_hour_is_2"), "work"),
    StdHabit("p.armstrong.13", "🔋", Tr("c_take_enough_time_to_recover"), Tr("c_resting_well_keeps_me_ready_for"), "leisure"),
    StdHabit("p.dahl.1", "✏️", Tr("c_sharpen_your_pencils_before_you_start"), Tr("c_a_small_ritual_to_begin"), "work"),
    StdHabit("p.dahl.2", "🛖", Tr("c_work_in_your_own_fixed_spot"), Tr("c_a_corner_that_s_just_for"), "work"),
    StdHabit("p.dahl.3", "⌛", Tr("c_write_for_two_hours_in_the"), Tr("c_stop_in_time_and_come_back"), "work"),
    StdHabit("p.dahl.5", "📃", Tr("c_write_the_opening_of_a_new"), Tr("c_every_new_opening_could_grow_into"), "work"),
    StdHabit("p.dahl.4", "💤", Tr("c_take_an_afternoon_nap"), Tr("c_lie_down_for_a_bit_after"), "leisure"),
    StdHabit("p.dahl.6", "📑", Tr("c_work_on_your_story_again_after"), Tr("c_with_fresh_eyes_i_see_what"), "work"),
    StdHabit("p.dali.3", "🌙", Tr("c_start_the_day_enjoying_who_you"), Tr("c_when_you_get_up_name_one"), "leisure"),
    StdHabit("p.dali.4", "🦋", Tr("c_quickly_sketch_a_strange_image"), Tr("c_i_show_my_imagination_directly_without"), "leisure"),
    StdHabit("p.dali.5", "🌀", Tr("c_write_down_a_strange_or_illogical"), Tr("c_i_welcome_strange_thoughts_instead_of"), "leisure"),
    StdHabit("p.dali.6", "🏺", Tr("c_study_classical_painting_techniques"), Tr("c_classical_technique_gives_my_imagination_the"), "work"),
    StdHabit("p.dali.7", "🐘", Tr("c_look_at_an_everyday_object_from"), Tr("c_familiar_things_become_mysterious_when_i"), "leisure"),
    StdHabit("p.dali.8", "🐚", Tr("c_collect_strange_images_and_inspiration"), Tr("c_unexpected_combinations_spark_my_imagination_the"), "leisure"),
    StdHabit("p.dali.9", "✂️", Tr("c_make_a_collage_of_incompatible_images"), Tr("c_bringing_unexpected_things_together_creates_new"), "leisure"),
    StdHabit("p.dali.2", "🏜️", Tr("c_work_in_the_best_daylight"), Tr("c_put_your_table_or_easel_by"), "work"),
    StdHabit("p.dali.1", "🔑", Tr("c_take_a_short_nap_with_a"), Tr("c_when_the_key_drops_you_wake"), "leisure"),
    StdHabit("p.dali.10", "🎭", Tr("c_make_a_sketch_where_dream_and"), Tr("c_bending_reality_and_making_my_imagination"), "work"),
    StdHabit("p.dali.11", "✨", Tr("c_make_a_drawing_without_a_plan"), Tr("c_without_a_plan_i_let_my"), "leisure"),
    StdHabit("p.dali.12", "🔮", Tr("c_look_at_your_paintings_and_search"), Tr("c_i_keep_finding_new_meanings_in"), "leisure"),
    StdHabit("p.dali.13", "🥚", Tr("c_save_a_special_thought_for_your"), Tr("c_my_imagination_keeps_taking_new_directions"), "leisure"),
    StdHabit("p.kafka.1", "🤸", Tr("c_do_ten_minutes_of_exercises_at"), Tr("c_fresh_air_and_a_bit_of"), "leisure"),
    StdHabit("p.kafka.2", "👫", Tr("c_take_an_evening_walk_with_a"), Tr("c_an_hour_or_on_your_own"), "leisure"),
    StdHabit("p.kafka.3", "🌃", Tr("c_write_in_the_evening_when_it"), Tr("c_even_after_an_ordinary_working_day"), "leisure"),
    StdHabit("p.babbage.1", "🔢", Tr("c_count_and_note_down_something_you"), Tr("c_a_few_numbers_a_day_say"), "leisure"),
    StdHabit("p.babbage.4", "➗", Tr("c_formulate_a_mathematical_or_technical_problem"), Tr("c_i_turn_a_curious_question_into"), "work"),
    StdHabit("p.babbage.5", "📊", Tr("c_review_your_earlier_calculations_and_notes"), Tr("c_i_build_on_my_earlier_work"), "work"),
    StdHabit("p.babbage.6", "🪜", Tr("c_break_a_complex_problem_into_small"), Tr("c_i_break_big_problems_into_steps"), "work"),
    StdHabit("p.babbage.2", "⚙️", Tr("c_spend_an_hour_on_your_own"), Tr("c_one_step_further_however_small"), "work"),
    StdHabit("p.babbage.7", "📏", Tr("c_draw_a_mechanical_design_on_paper"), Tr("c_i_give_technical_ideas_a_clear"), "work"),
    StdHabit("p.babbage.8", "✔️", Tr("c_check_calculations_and_look_for_errors"), Tr("c_accurate_calculations_are_indispensable_to_me"), "work"),
    StdHabit("p.babbage.9", "🏭", Tr("c_investigate_how_a_device_or_system"), Tr("c_i_want_to_know_how_systems"), "work"),
    StdHabit("p.babbage.10", "🧱", Tr("c_test_a_technical_idea_with_a"), Tr("c_a_small_model_shows_whether_my"), "work"),
    StdHabit("p.babbage.11", "🎤", Tr("c_explain_your_design_or_calculations_to"), Tr("c_i_explain_my_design_and_let"), "work"),
    StdHabit("p.babbage.12", "🔭", Tr("c_read_about_a_new_scientific_development"), Tr("c_new_science_keeps_opening_up_new"), "leisure"),
    StdHabit("p.babbage.13", "🖇️", Tr("c_carefully_update_your_technical_notes"), Tr("c_i_keep_my_designs_and_calculations"), "work"),
    StdHabit("p.babbage.3", "🥂", Tr("c_invite_people_for_an_evening_of"), Tr("c_once_a_week_on_saturday"), "leisure"),
    StdHabit("p.babbage.14", "🌐", Tr("c_exchange_ideas_with_other_scientists_and"), Tr("c_sharing_knowledge_takes_us_further_than"), "work")
)
val STD_HABIT_BY_KEY: Map<String, StdHabit> = STD_HABITS.associateBy { it.key }

/*
 * Inspiratiebibliotheek (correctie december 2026). Alleen voor ontwikkelaars; deze bronnen en toelichtingen horen niet in de app.
 * - Habits staan in de volgorde van een dag (dagdelen bepalen alleen de volgorde, het zijn geen tijdstippen).
 * - Alleen historisch onderbouwde dagen en tijden staan in PERSON_REC; de rest heeft geen dagen en geen tijd.
 * - Franklin: eigen dagschema voor 24 uur in zijn autobiografie (een plan voor zelfverbetering dat hij niet altijd volhield).
 * - Darwin: dagindeling beschreven door zijn zoon Francis. De wandeling van 12:00 is het rondje over de Sandwalk; hij liep ook
 *   rond 07:00 en 16:00 een korte wandeling. De avondspelletjes (na de lichte avondmaaltijd) hadden geen vast begintijdstip.
 *   "Neem 's middags rust" was tot 12-2026 de gedeelde standaardhabit s06 ("s06@darwin"); nu een eigen habit p.darwin.3.
 * - Kant: vroeg opstaan en thee om 05:00; de tijd van zijn wandeling verschilt tussen beschrijvingen, dus geen tijd.
 * - Murakami: routine tijdens het schrijven van romans (op om 04:00, slapen rond 21:00); sport, literatuur en muziek 's middags
 *   zonder vast kloktijdstip. Geldt voor zijn intensieve schrijfperiodes, niet noodzakelijk voor elke levensfase.
 * - Beethoven: stond rond 05:00 op en begon daarna te werken; alleen "Begin vroeg met componeren" krijgt 05:00, zonder weekdagen.
 * - Monet: ochtendronde in de tuin vóór zonsopkomst; geen kloktijd omdat zonsopkomst per seizoen verschilt.
 * - Gandhi: dagschema van Sevagram Ashram; wekelijkse stilte op maandag (alleen maandag, geen tijd).
 * - Dahl: schreef zeven dagen per week, 10:00-12:00 en 16:00-18:00 (soms wordt 10:30 genoemd; 10:00 is de standaard).
 * - Kafka: brief aan Felice Bauer (november 1912): tien minuten oefeningen, ongeveer een uur wandelen, schrijven vanaf 22:30
 *   (soms pas 23:30). Geen vaste weekdagen genoemd, dus geen dagen.
 * - Van Gogh, Da Vinci, Einstein, Tesla, Armstrong, Dalí, Babbage: geen betrouwbaar vast schema, dus geen dagen of tijden en geen
 *   dagschema. Dalí's dutje met de sleutel was 's middags, zonder vaststaand tijdstip. Babbage hield zaterdagse bijeenkomsten
 *   (alleen zaterdag, geen tijd). Armstrong: inspirerend profiel op basis van zijn werk als testpiloot en astronaut, geen
 *   bewering dat hij elke routine dagelijks deed.
 */
val STD_PEOPLE: List<StdPerson> = listOf(
    StdPerson("franklin", "📜", "Benjamin Franklin", Tr("c_statesman_and_inventor_1706_1790"),
        listOf("05:00" to Tr("c_get_up_wash_and_choose_an"), "08:00" to Tr("c_work_2"), "12:00" to Tr("c_read_do_the_accounts_and_have"), "14:00" to Tr("c_work_2"), "18:00" to Tr("c_put_everything_in_its_place_dinner"), "21:00" to Tr("c_look_back_what_good_have_i"), "22:00" to Tr("c_sleep")),
        listOf("p.franklin.1", "p.franklin.5", "p.franklin.6", "p.franklin.3", "p.franklin.2", "p.franklin.4")),
    StdPerson("darwin", "🐢", "Charles Darwin", Tr("c_naturalist_1809_1882"),
        listOf("07:45" to Tr("c_short_walk_and_breakfast"), "08:00" to Tr("c_first_90_minute_work_block"), "09:30" to Tr("c_read_letters"), "10:30" to Tr("c_second_work_block"), "12:00" to Tr("c_walk_his_own_sand_path_with"), "13:00" to Tr("c_lunch_and_writing_letters"), "15:00" to Tr("c_rest_with_a_book_or_being"), "16:30" to Tr("c_last_one_hour_work_block"), "18:00" to Tr("c_dinner_board_game_and_reading")),
        listOf("p.darwin.1", "p.darwin.2", "p.darwin.3", "p.darwin.4")),
    StdPerson("kant", "🧠", "Immanuel Kant", Tr("c_philosopher_1724_1804"),
        listOf("05:00" to Tr("c_get_up_drink_tea_and_think"), "07:00" to Tr("c_teach_and_write"), "13:00" to Tr("c_hot_meal_with_guests_and_conversation"), "15:30" to Tr("c_daily_walk_so_punctual_that_neighbours"), "19:00" to Tr("c_reading_and_quiet_work"), "22:00" to Tr("c_sleep")),
        listOf("p.kant.1", "p.kant.2", "p.kant.3")),
    StdPerson("murakami", "🏃", "Haruki Murakami", Tr("c_writer_born_1949"),
        listOf("04:00" to Tr("c_get_up"), "04:30" to Tr("c_write_for_five_to_six_hours"), "10:00" to Tr("c_run_ten_kilometres_or_swim_1500"), "12:00" to Tr("c_read_and_listen_to_music"), "21:00" to Tr("c_sleep")),
        listOf("p.murakami.1", "p.murakami.2", "p.murakami.3", "p.murakami.5", "p.murakami.4")),
    StdPerson("beethoven", "🎼", "Ludwig van Beethoven", Tr("c_composer_1770_1827"),
        listOf("05:00" to Tr("c_get_up_and_make_coffee_reportedly"), "07:00" to Tr("c_compose_at_his_desk"), "14:00" to Tr("c_lunch"), "15:00" to Tr("c_long_walk_with_a_sketchbook_in"), "19:00" to Tr("c_reading_or_the_newspaper_sometimes_a"), "22:00" to Tr("c_sleep")),
        listOf("p.beethoven.1", "p.beethoven.4", "p.beethoven.3", "p.beethoven.5", "p.beethoven.6", "p.beethoven.2", "p.beethoven.7")),
    StdPerson("vangogh", "🌻", "Vincent van Gogh", Tr("c_painter_1853_1890"),
        emptyList(),
        listOf("p.vangogh.3", "p.vangogh.1", "p.vangogh.4", "p.vangogh.5", "p.vangogh.6", "p.vangogh.7", "p.vangogh.8", "p.vangogh.9", "p.vangogh.10", "p.vangogh.2", "p.vangogh.11", "p.vangogh.12")),
    StdPerson("monet", "🌸", "Claude Monet", Tr("c_painter_1840_1926"),
        emptyList(),
        listOf("p.monet.1", "p.monet.4", "p.monet.2", "p.monet.5", "p.monet.3", "p.monet.6", "p.monet.7", "p.monet.8", "p.monet.9", "p.monet.10", "p.monet.11", "p.monet.12")),
    StdPerson("davinci", "🖋️", "Leonardo da Vinci", Tr("c_artist_and_inventor_1452_1519"),
        emptyList(),
        listOf("p.davinci.1", "p.davinci.3", "p.davinci.2", "p.davinci.4", "p.davinci.5", "p.davinci.6", "p.davinci.7", "p.davinci.8", "p.davinci.9", "p.davinci.10", "p.davinci.11", "p.davinci.12", "p.davinci.13")),
    StdPerson("einstein", "⚛️", "Albert Einstein", Tr("c_physicist_1879_1955"),
        emptyList(),
        listOf("p.einstein.5", "p.einstein.6", "p.einstein.7", "p.einstein.8", "p.einstein.9", "p.einstein.3", "p.einstein.10", "p.einstein.11", "p.einstein.4", "p.einstein.12", "p.einstein.2", "p.einstein.13", "p.einstein.1")),
    StdPerson("gandhi", "🕊️", "Mahatma Gandhi", Tr("c_independence_leader_1869_1948"),
        listOf("04:00" to Tr("c_get_up_and_pray"), "07:00" to Tr("c_walk"), "08:00" to Tr("c_simple_breakfast_and_work_in_the"), "16:30" to Tr("c_an_hour_of_spinning_at_the"), "14:00" to Tr("c_read_write_and_answer_letters"), "19:00" to Tr("c_evening_prayer"), "21:00" to Tr("c_sleep_one_day_a_week_he")),
        listOf("p.gandhi.1", "p.gandhi.2", "p.gandhi.4", "p.gandhi.5", "p.gandhi.3", "p.gandhi.6", "p.gandhi.7")),
    StdPerson("tesla", "⚡", "Nikola Tesla", Tr("c_inventor_1856_1943"),
        emptyList(),
        listOf("p.tesla.1", "p.tesla.4", "p.tesla.5", "p.tesla.6", "p.tesla.7", "p.tesla.8", "p.tesla.9", "p.tesla.10", "p.tesla.11", "p.tesla.2", "p.tesla.3", "p.tesla.12", "p.tesla.13")),
    StdPerson("armstrong", "🚀", "Neil Armstrong", Tr("c_astronaut_1930_2012"),
        emptyList(),
        listOf("p.armstrong.1", "p.armstrong.4", "p.armstrong.5", "p.armstrong.6", "p.armstrong.2", "p.armstrong.7", "p.armstrong.8", "p.armstrong.9", "p.armstrong.10", "p.armstrong.11", "p.armstrong.12", "p.armstrong.3", "p.armstrong.13")),
    StdPerson("dahl", "🍫", "Roald Dahl", Tr("c_writer_1916_1990"),
        listOf("10:00" to Tr("c_sharpen_six_pencils_and_write_in"), "12:00" to Tr("c_lunch"), "13:30" to Tr("c_afternoon_nap"), "16:00" to Tr("c_tea_then_more_writing"), "18:00" to Tr("c_stop_and_have_a_drink_before")),
        listOf("p.dahl.1", "p.dahl.2", "p.dahl.3", "p.dahl.5", "p.dahl.4", "p.dahl.6")),
    StdPerson("dali", "🕰️", "Salvador Dalí", Tr("c_painter_1904_1989"),
        emptyList(),
        listOf("p.dali.3", "p.dali.4", "p.dali.5", "p.dali.6", "p.dali.7", "p.dali.8", "p.dali.9", "p.dali.2", "p.dali.1", "p.dali.10", "p.dali.11", "p.dali.12", "p.dali.13")),
    StdPerson("kafka", "🪲", "Franz Kafka", Tr("c_writer_1883_1924"),
        listOf("08:00" to Tr("c_work_at_the_insurance_office_until"), "14:30" to Tr("c_lunch"), "15:30" to Tr("c_sleep_until_half_past_seven"), "19:30" to Tr("c_ten_minutes_of_exercises_at_the"), "19:40" to Tr("c_an_hour_s_walk_alone_or"), "21:00" to Tr("c_dinner_with_his_family"), "22:30" to Tr("c_write_until_one_two_or_three")),
        listOf("p.kafka.1", "p.kafka.2", "p.kafka.3")),
    StdPerson("babbage", "🧮", "Charles Babbage", Tr("c_mathematician_and_inventor_1791_1871"),
        emptyList(),
        listOf("p.babbage.1", "p.babbage.4", "p.babbage.5", "p.babbage.6", "p.babbage.2", "p.babbage.7", "p.babbage.8", "p.babbage.9", "p.babbage.10", "p.babbage.11", "p.babbage.12", "p.babbage.13", "p.babbage.3", "p.babbage.14"))
)
val STD_PERSON_BY_KEY: Map<String, StdPerson> = STD_PEOPLE.associateBy { it.key }

/** Geen dagen gekozen: de gebruiker plant zelf (12-2026). */
val NO_DAYS: Set<Int> = emptySet()
/**
 * 4.9: aanbevolen tijden en dagen voor de habits van bekende personen (1 = maandag … 7 = zondag), voor elke persoonshabit.
 * Een kopie in Habits neemt ze over, zodat je hem meteen kunt inplannen.
 * 12-2026: alleen historisch onderbouwde dagen en tijden (zie het commentaar bij [STD_PEOPLE]); anders geen tijd en [NO_DAYS].
 * Sleutel "habit@persoon" voor een gedeelde standaardhabit (nu niet meer in gebruik).
 */
val PERSON_REC_1226: Map<String, Pair<List<String>, Set<Int>>> = mapOf(
    "p.franklin.1" to (listOf("06:00") to ALL_DAYS),
    "p.franklin.5" to (listOf("12:00") to ALL_DAYS),
    "p.franklin.6" to (listOf("12:00") to ALL_DAYS),
    "p.franklin.3" to (listOf("18:00") to ALL_DAYS),
    "p.franklin.2" to (listOf("21:00") to ALL_DAYS),
    "p.franklin.4" to (listOf("22:00") to ALL_DAYS),
    "p.darwin.1" to (listOf("08:00") to ALL_DAYS),
    "p.darwin.2" to (listOf("12:00") to ALL_DAYS),
    "p.darwin.3" to (listOf("15:00") to ALL_DAYS),
    "p.darwin.4" to (emptyList<String>() to ALL_DAYS),
    "p.kant.1" to (listOf("05:00") to ALL_DAYS),
    "p.kant.2" to (listOf("05:00") to ALL_DAYS),
    "p.kant.3" to (emptyList<String>() to ALL_DAYS),
    "p.murakami.1" to (listOf("04:00") to ALL_DAYS),
    "p.murakami.2" to (emptyList<String>() to ALL_DAYS),
    "p.murakami.3" to (emptyList<String>() to ALL_DAYS),
    "p.murakami.5" to (emptyList<String>() to ALL_DAYS),
    "p.murakami.4" to (listOf("21:00") to ALL_DAYS),
    "p.beethoven.1" to (emptyList<String>() to NO_DAYS),
    "p.beethoven.4" to (listOf("05:00") to NO_DAYS),
    "p.beethoven.3" to (emptyList<String>() to NO_DAYS),
    "p.beethoven.5" to (emptyList<String>() to NO_DAYS),
    "p.beethoven.6" to (emptyList<String>() to NO_DAYS),
    "p.beethoven.2" to (emptyList<String>() to NO_DAYS),
    "p.beethoven.7" to (emptyList<String>() to NO_DAYS),
    "p.vangogh.3" to (emptyList<String>() to NO_DAYS),
    "p.vangogh.1" to (emptyList<String>() to NO_DAYS),
    "p.vangogh.4" to (emptyList<String>() to NO_DAYS),
    "p.vangogh.5" to (emptyList<String>() to NO_DAYS),
    "p.vangogh.6" to (emptyList<String>() to NO_DAYS),
    "p.vangogh.7" to (emptyList<String>() to NO_DAYS),
    "p.vangogh.8" to (emptyList<String>() to NO_DAYS),
    "p.vangogh.9" to (emptyList<String>() to NO_DAYS),
    "p.vangogh.10" to (emptyList<String>() to NO_DAYS),
    "p.vangogh.2" to (emptyList<String>() to NO_DAYS),
    "p.vangogh.11" to (emptyList<String>() to NO_DAYS),
    "p.vangogh.12" to (emptyList<String>() to NO_DAYS),
    "p.monet.1" to (emptyList<String>() to ALL_DAYS),
    "p.monet.4" to (emptyList<String>() to NO_DAYS),
    "p.monet.2" to (emptyList<String>() to ALL_DAYS),
    "p.monet.5" to (emptyList<String>() to NO_DAYS),
    "p.monet.3" to (emptyList<String>() to NO_DAYS),
    "p.monet.6" to (emptyList<String>() to NO_DAYS),
    "p.monet.7" to (emptyList<String>() to NO_DAYS),
    "p.monet.8" to (emptyList<String>() to NO_DAYS),
    "p.monet.9" to (emptyList<String>() to NO_DAYS),
    "p.monet.10" to (emptyList<String>() to NO_DAYS),
    "p.monet.11" to (emptyList<String>() to NO_DAYS),
    "p.monet.12" to (emptyList<String>() to NO_DAYS),
    "p.davinci.1" to (emptyList<String>() to NO_DAYS),
    "p.davinci.3" to (emptyList<String>() to NO_DAYS),
    "p.davinci.2" to (emptyList<String>() to NO_DAYS),
    "p.davinci.4" to (emptyList<String>() to NO_DAYS),
    "p.davinci.5" to (emptyList<String>() to NO_DAYS),
    "p.davinci.6" to (emptyList<String>() to NO_DAYS),
    "p.davinci.7" to (emptyList<String>() to NO_DAYS),
    "p.davinci.8" to (emptyList<String>() to NO_DAYS),
    "p.davinci.9" to (emptyList<String>() to NO_DAYS),
    "p.davinci.10" to (emptyList<String>() to NO_DAYS),
    "p.davinci.11" to (emptyList<String>() to NO_DAYS),
    "p.davinci.12" to (emptyList<String>() to NO_DAYS),
    "p.davinci.13" to (emptyList<String>() to NO_DAYS),
    "p.einstein.5" to (emptyList<String>() to NO_DAYS),
    "p.einstein.6" to (emptyList<String>() to NO_DAYS),
    "p.einstein.7" to (emptyList<String>() to NO_DAYS),
    "p.einstein.8" to (emptyList<String>() to NO_DAYS),
    "p.einstein.9" to (emptyList<String>() to NO_DAYS),
    "p.einstein.3" to (emptyList<String>() to NO_DAYS),
    "p.einstein.10" to (emptyList<String>() to NO_DAYS),
    "p.einstein.11" to (emptyList<String>() to NO_DAYS),
    "p.einstein.4" to (emptyList<String>() to NO_DAYS),
    "p.einstein.12" to (emptyList<String>() to NO_DAYS),
    "p.einstein.2" to (emptyList<String>() to NO_DAYS),
    "p.einstein.13" to (emptyList<String>() to NO_DAYS),
    "p.einstein.1" to (emptyList<String>() to NO_DAYS),
    "p.gandhi.1" to (listOf("04:20") to ALL_DAYS),
    "p.gandhi.2" to (listOf("07:00") to ALL_DAYS),
    "p.gandhi.4" to (listOf("07:00") to ALL_DAYS),
    "p.gandhi.5" to (listOf("07:00") to ALL_DAYS),
    "p.gandhi.3" to (emptyList<String>() to setOf(1)),
    "p.gandhi.6" to (listOf("16:30") to ALL_DAYS),
    "p.gandhi.7" to (listOf("18:30") to ALL_DAYS),
    "p.tesla.1" to (emptyList<String>() to NO_DAYS),
    "p.tesla.4" to (emptyList<String>() to NO_DAYS),
    "p.tesla.5" to (emptyList<String>() to NO_DAYS),
    "p.tesla.6" to (emptyList<String>() to NO_DAYS),
    "p.tesla.7" to (emptyList<String>() to NO_DAYS),
    "p.tesla.8" to (emptyList<String>() to NO_DAYS),
    "p.tesla.9" to (emptyList<String>() to NO_DAYS),
    "p.tesla.10" to (emptyList<String>() to NO_DAYS),
    "p.tesla.11" to (emptyList<String>() to NO_DAYS),
    "p.tesla.2" to (emptyList<String>() to NO_DAYS),
    "p.tesla.3" to (emptyList<String>() to NO_DAYS),
    "p.tesla.12" to (emptyList<String>() to NO_DAYS),
    "p.tesla.13" to (emptyList<String>() to NO_DAYS),
    "p.armstrong.1" to (emptyList<String>() to NO_DAYS),
    "p.armstrong.4" to (emptyList<String>() to NO_DAYS),
    "p.armstrong.5" to (emptyList<String>() to NO_DAYS),
    "p.armstrong.6" to (emptyList<String>() to NO_DAYS),
    "p.armstrong.2" to (emptyList<String>() to NO_DAYS),
    "p.armstrong.7" to (emptyList<String>() to NO_DAYS),
    "p.armstrong.8" to (emptyList<String>() to NO_DAYS),
    "p.armstrong.9" to (emptyList<String>() to NO_DAYS),
    "p.armstrong.10" to (emptyList<String>() to NO_DAYS),
    "p.armstrong.11" to (emptyList<String>() to NO_DAYS),
    "p.armstrong.12" to (emptyList<String>() to NO_DAYS),
    "p.armstrong.3" to (emptyList<String>() to NO_DAYS),
    "p.armstrong.13" to (emptyList<String>() to NO_DAYS),
    "p.dahl.1" to (emptyList<String>() to ALL_DAYS),
    "p.dahl.2" to (listOf("10:00") to ALL_DAYS),
    "p.dahl.3" to (listOf("10:00") to ALL_DAYS),
    "p.dahl.5" to (listOf("10:00") to ALL_DAYS),
    "p.dahl.4" to (emptyList<String>() to ALL_DAYS),
    "p.dahl.6" to (listOf("16:00") to ALL_DAYS),
    "p.dali.3" to (emptyList<String>() to NO_DAYS),
    "p.dali.4" to (emptyList<String>() to NO_DAYS),
    "p.dali.5" to (emptyList<String>() to NO_DAYS),
    "p.dali.6" to (emptyList<String>() to NO_DAYS),
    "p.dali.7" to (emptyList<String>() to NO_DAYS),
    "p.dali.8" to (emptyList<String>() to NO_DAYS),
    "p.dali.9" to (emptyList<String>() to NO_DAYS),
    "p.dali.2" to (emptyList<String>() to NO_DAYS),
    "p.dali.1" to (emptyList<String>() to NO_DAYS),
    "p.dali.10" to (emptyList<String>() to NO_DAYS),
    "p.dali.11" to (emptyList<String>() to NO_DAYS),
    "p.dali.12" to (emptyList<String>() to NO_DAYS),
    "p.dali.13" to (emptyList<String>() to NO_DAYS),
    "p.kafka.1" to (listOf("19:30") to NO_DAYS),
    "p.kafka.2" to (listOf("19:40") to NO_DAYS),
    "p.kafka.3" to (listOf("22:30") to NO_DAYS),
    "p.babbage.1" to (emptyList<String>() to NO_DAYS),
    "p.babbage.4" to (emptyList<String>() to NO_DAYS),
    "p.babbage.5" to (emptyList<String>() to NO_DAYS),
    "p.babbage.6" to (emptyList<String>() to NO_DAYS),
    "p.babbage.2" to (emptyList<String>() to NO_DAYS),
    "p.babbage.7" to (emptyList<String>() to NO_DAYS),
    "p.babbage.8" to (emptyList<String>() to NO_DAYS),
    "p.babbage.9" to (emptyList<String>() to NO_DAYS),
    "p.babbage.10" to (emptyList<String>() to NO_DAYS),
    "p.babbage.11" to (emptyList<String>() to NO_DAYS),
    "p.babbage.12" to (emptyList<String>() to NO_DAYS),
    "p.babbage.13" to (emptyList<String>() to NO_DAYS),
    "p.babbage.3" to (emptyList<String>() to setOf(6)),
    "p.babbage.14" to (emptyList<String>() to NO_DAYS),
)

/* ---------------- 5.10: dagen van beroemde personen (gelijk aan de webversie 5.15, punt 37) ---------------- */

/**
 * Zekerheid van de dagen van een habit bij een bekend persoon (bron: famous-days.json, nagelopen op 14 december 2026).
 * [certainty]: "documented" (met [sourceUrl]), "likely" of "estimate"; bij de laatste twee toont de app het label Inschatting.
 * [days]: 1 = maandag tot 7 = zondag. Een habit die niet in het bestand staat (p.dali.1) houdt geen dagen.
 */
class FamousDays(val days: List<Int>, val certainty: String, val sources: List<String>, val sourceUrl: String?)

private val FAMOUS_DAYS: Map<String, FamousDays> by lazy {
    val stream = FamousDays::class.java.classLoader?.getResourceAsStream("famous-days.json") ?: return@lazy emptyMap()
    val o = org.json.JSONObject(stream.bufferedReader(Charsets.UTF_8).use { it.readText() })
    val out = linkedMapOf<String, FamousDays>()
    for (k in o.keys()) {
        val e = o.optJSONObject(k) ?: continue
        val da = e.optJSONArray("days") ?: continue
        val days = (0 until da.length()).map { da.optInt(it) }.filter { it in 1..7 }
        val cert = e.optString("certainty").takeIf { it == "documented" || it == "likely" || it == "estimate" } ?: continue
        if (days.isEmpty() || k !in STD_HABIT_BY_KEY) continue
        val src = e.optJSONArray("sources")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
        out[k] = FamousDays(days, cert, src, e.optString("sourceUrl").takeIf { it.isNotEmpty() })
    }
    out
}
fun famousDays(key: String?): FamousDays? = key?.let { FAMOUS_DAYS[it] }
/** Sleutels met dagen uit het bestand (voor tests). */
fun famousDaysKeys(): Set<String> = FAMOUS_DAYS.keys

/**
 * Aanbevolen tijden en dagen voor de habits van bekende personen (1 = maandag tot 7 = zondag): de tijden uit 12-2026 ([PERSON_REC_1226]),
 * de dagen uit famous-days.json. Zonder regel in dat bestand blijven de dagen van 12-2026 staan.
 */
val PERSON_REC: Map<String, Pair<List<String>, Set<Int>>> by lazy {
    PERSON_REC_1226.mapValues { (k, v) -> famousDays(k)?.let { v.first to it.days.toSet() } ?: v }
}


/**
 * 5.5: de iconen die in 5.4 dubbel waren. Een standaardhabit die nog precies dit oude icoon heeft, krijgt eenmalig zijn nieuwe, unieke icoon
 * (zie [Db.migrateIcons55]); een zelf gekozen icoon blijft altijd staan.
 */
val OLD_ICONS_54: Map<String, String> = mapOf(
    "v06" to "📵",
    "s22" to "🧘",
    "s35" to "✏️",
    "p.franklin.1" to "🌅",
    "p.franklin.2" to "📓",
    "p.franklin.3" to "🧹",
    "p.franklin.4" to "😴",
    "p.darwin.2" to "🚶",
    "p.darwin.4" to "🎲",
    "p.kant.2" to "🍵",
    "p.kant.3" to "🚶",
    "p.murakami.1" to "✍️",
    "p.murakami.3" to "🎧",
    "p.murakami.4" to "😴",
    "p.beethoven.2" to "🚶",
    "p.beethoven.3" to "📓",
    "p.vangogh.1" to "🎨",
    "p.monet.3" to "🎨",
    "p.davinci.1" to "📓",
    "p.davinci.3" to "📋",
    "p.einstein.1" to "😴",
    "p.einstein.3" to "🚶",
    "p.gandhi.1" to "🙏",
    "p.tesla.2" to "🕊️",
    "p.tesla.3" to "🚶",
    "p.armstrong.3" to "📚",
    "p.dahl.3" to "⏱️",
    "p.dahl.4" to "🛌",
    "p.kafka.2" to "🚶",
    "p.kafka.3" to "✍️")

/** 5.10: korte naam van bekende personen (de wisselknop en meldingen), gelijk aan web. */
val STD_SHORT_NAMES: Map<String, String> = mapOf(
    "franklin" to "Franklin", "darwin" to "Darwin", "kant" to "Kant", "murakami" to "Murakami", "beethoven" to "Beethoven", "vangogh" to "Van Gogh",
    "monet" to "Monet", "davinci" to "Da Vinci", "einstein" to "Einstein", "gandhi" to "Gandhi", "tesla" to "Tesla", "armstrong" to "Armstrong",
    "dahl" to "Dahl", "dali" to "Dalí", "kafka" to "Kafka", "babbage" to "Babbage",
)
/**
 * 5.5: vaste sorteersleutels (achternaam, dan voornaam) voor de bekende personen. Tussenvoegsels (van, da) tellen niet mee:
 * "Vincent van Gogh" staat bij de G, "Leonardo da Vinci" bij de V. Een persoon met een eigen naam gebruikt [surnameKey].
 */
val STD_SORT_KEYS: Map<String, String> = mapOf(
    "franklin" to "Franklin Benjamin", "darwin" to "Darwin Charles", "kant" to "Kant Immanuel", "murakami" to "Murakami Haruki",
    "beethoven" to "Beethoven Ludwig", "vangogh" to "Gogh Vincent", "monet" to "Monet Claude", "davinci" to "Vinci Leonardo",
    "einstein" to "Einstein Albert", "gandhi" to "Gandhi Mahatma", "tesla" to "Tesla Nikola", "armstrong" to "Armstrong Neil",
    "dahl" to "Dahl Roald", "dali" to "Dalí Salvador", "kafka" to "Kafka Franz", "babbage" to "Babbage Charles")
