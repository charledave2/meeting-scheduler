CREATE TABLE IF NOT EXISTS `account_tool_access` (
	`account_id` integer PRIMARY KEY NOT NULL,
	`access_json` text DEFAULT '{}' NOT NULL,
	`updated_at` text DEFAULT CURRENT_TIMESTAMP NOT NULL
);
--> statement-breakpoint
CREATE TABLE IF NOT EXISTS `account_profile_photos` (
	`account_id` integer PRIMARY KEY NOT NULL,
	`photo_data_url` text NOT NULL,
	`updated_at` text DEFAULT CURRENT_TIMESTAMP NOT NULL
);
--> statement-breakpoint
CREATE TABLE IF NOT EXISTS `assignment_reminder_deliveries` (
	`schedule_id` integer NOT NULL,
	`member_id` integer NOT NULL,
	`reminder_date` text NOT NULL,
	`sent_at` text DEFAULT CURRENT_TIMESTAMP NOT NULL,
	PRIMARY KEY(`schedule_id`, `member_id`, `reminder_date`),
	FOREIGN KEY (`schedule_id`) REFERENCES `schedules`(`id`) ON UPDATE no action ON DELETE cascade,
	FOREIGN KEY (`member_id`) REFERENCES `members`(`id`) ON UPDATE no action ON DELETE cascade
);
