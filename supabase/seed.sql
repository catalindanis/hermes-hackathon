-- seed.sql: server-side config and v1 goal templates. Safe to run more than once.
-- Adding a goal template on an existing metric is one row here (ADR 0005).
-- Metric types and params: docs/architecture.md (Goal metric types).

insert into public.app_config (key, value) values
  ('group.maxMembers',        '6'::jsonb),
  ('goals.maxActivePerGroup', '2'::jsonb),
  ('recap.minMembers',        '3'::jsonb),
  ('referral.bonusDays',      '7'::jsonb),
  ('plus.days',               '30'::jsonb),
  ('plus.yearlyDays',         '365'::jsonb)
on conflict (key) do update set value = excluded.value;

insert into public.goal_templates
  (id, metric_type, params, title_key, default_duration_days, default_required_days, success_rule, active)
values
  ('instagram_max_1h',        'app_max_minutes',
   '{"package": "com.instagram.android", "maxMinutes": 60}'::jsonb,
   'goal_title_instagram_max_1h',        7, 5, 'all_members_same_day', true),
  ('no_phone_after_11pm',     'curfew',
   '{"from": "23:00", "to": "05:00"}'::jsonb,
   'goal_title_no_phone_after_11pm',     7, 5, 'all_members_same_day', true),
  ('social_max_3h',           'category_max_minutes',
   '{"category": "social", "maxMinutes": 180}'::jsonb,
   'goal_title_social_max_3h',           7, 5, 'all_members_same_day', true),
  ('gain_30min_vs_last_week', 'improve_vs_last_week',
   '{"category": "social", "weeklyMinutes": 30}'::jsonb,
   'goal_title_gain_30min_vs_last_week', 7, 5, 'all_members_same_day', true)
on conflict (id) do update set
  metric_type           = excluded.metric_type,
  params                = excluded.params,
  title_key             = excluded.title_key,
  default_duration_days = excluded.default_duration_days,
  default_required_days = excluded.default_required_days,
  success_rule          = excluded.success_rule,
  active                = excluded.active;
