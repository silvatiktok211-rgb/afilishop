export type Json =
  | string
  | number
  | boolean
  | null
  | { [key: string]: Json | undefined }
  | Json[]

export type Database = {
  // Allows to automatically instantiate createClient with right options
  // instead of createClient<Database, { PostgrestVersion: 'XX' }>(URL, KEY)
  __InternalSupabase: {
    PostgrestVersion: "14.5"
  }
  public: {
    Tables: {
      account_age_assurance: {
        Row: {
          age: number | null
          age_band: string
          age_lower: number | null
          age_upper: number | null
          age_verification_status: string
          age_verified_at: string | null
          ban_reason: string | null
          date_of_birth: string | null
          declared_birth_date: string | null
          install_id_hash: string | null
          last_checked_at: string | null
          last_suspicion_check: string | null
          status: string
          suspicion_score: number
          updated_at: string
          user_id: string
          verification_provider: string | null
          verification_requested_at: string | null
          verified_at: string | null
          verified_birth_date: string | null
        }
        ComputedFields: never
        Insert: {
          age?: number | null
          age_band?: string
          age_lower?: number | null
          age_upper?: number | null
          age_verification_status?: string
          age_verified_at?: string | null
          ban_reason?: string | null
          date_of_birth?: never
          declared_birth_date?: string | null
          install_id_hash?: string | null
          last_checked_at?: string | null
          last_suspicion_check?: string | null
          status?: string
          suspicion_score?: number
          updated_at?: string
          user_id: string
          verification_provider?: string | null
          verification_requested_at?: string | null
          verified_at?: string | null
          verified_birth_date?: string | null
        }
        Update: {
          age?: number | null
          age_band?: string
          age_lower?: number | null
          age_upper?: number | null
          age_verification_status?: string
          age_verified_at?: string | null
          ban_reason?: string | null
          date_of_birth?: never
          declared_birth_date?: string | null
          install_id_hash?: string | null
          last_checked_at?: string | null
          last_suspicion_check?: string | null
          status?: string
          suspicion_score?: number
          updated_at?: string
          user_id?: string
          verification_provider?: string | null
          verification_requested_at?: string | null
          verified_at?: string | null
          verified_birth_date?: string | null
        }
        Relationships: []
      }
      ai_agent_runs: {
        Row: {
          agent: string
          created_at: string
          duration_ms: number | null
          error: string | null
          id: string
          items_analyzed: number
          model: string | null
          run_by: string | null
          suggestions_created: number
        }
        ComputedFields: never
        Insert: {
          agent: string
          created_at?: string
          duration_ms?: number | null
          error?: string | null
          id?: string
          items_analyzed?: number
          model?: string | null
          run_by?: string | null
          suggestions_created?: number
        }
        Update: {
          agent?: string
          created_at?: string
          duration_ms?: number | null
          error?: string | null
          id?: string
          items_analyzed?: number
          model?: string | null
          run_by?: string | null
          suggestions_created?: number
        }
        Relationships: []
      }
      ai_moderation_events: {
        Row: {
          action: string
          author_id: string | null
          categories: string[]
          confidence: number | null
          content_hash: string
          content_id: string
          content_type: string
          conversation_id: string | null
          cost_usd: number
          created_at: string
          error: string | null
          excerpt: string | null
          id: string
          input_tokens: number
          model: string | null
          output_tokens: number
          provider: string | null
          reason: string | null
          reused_from: string | null
          reviewed_at: string | null
          reviewed_by: string | null
          risk_level: string | null
          status: string
        }
        ComputedFields: never
        Insert: {
          action?: string
          author_id?: string | null
          categories?: string[]
          confidence?: number | null
          content_hash: string
          content_id: string
          content_type: string
          conversation_id?: string | null
          cost_usd?: number
          created_at?: string
          error?: string | null
          excerpt?: string | null
          id?: string
          input_tokens?: number
          model?: string | null
          output_tokens?: number
          provider?: string | null
          reason?: string | null
          reused_from?: string | null
          reviewed_at?: string | null
          reviewed_by?: string | null
          risk_level?: string | null
          status?: string
        }
        Update: {
          action?: string
          author_id?: string | null
          categories?: string[]
          confidence?: number | null
          content_hash?: string
          content_id?: string
          content_type?: string
          conversation_id?: string | null
          cost_usd?: number
          created_at?: string
          error?: string | null
          excerpt?: string | null
          id?: string
          input_tokens?: number
          model?: string | null
          output_tokens?: number
          provider?: string | null
          reason?: string | null
          reused_from?: string | null
          reviewed_at?: string | null
          reviewed_by?: string | null
          risk_level?: string | null
          status?: string
        }
        Relationships: [
          {
            foreignKeyName: "ai_moderation_events_conversation_id_fkey"
            columns: ["conversation_id"]
            isOneToOne: false
            referencedRelation: "conversations"
            referencedColumns: ["id"]
          },
        ]
      }
      ai_moderation_settings: {
        Row: {
          abuse_threshold: number
          alert_from_level: string
          analyze_comments: boolean
          analyze_messages: boolean
          daily_request_limit: number
          enabled: boolean
          endpoint_url: string | null
          hide_from_level: string
          id: number
          model: string
          paused_reason: string | null
          price_input_per_mtok: number
          price_output_per_mtok: number
          provider: string
          retention_days: number
          updated_at: string
        }
        ComputedFields: never
        Insert: {
          abuse_threshold?: number
          alert_from_level?: string
          analyze_comments?: boolean
          analyze_messages?: boolean
          daily_request_limit?: number
          enabled?: boolean
          endpoint_url?: string | null
          hide_from_level?: string
          id?: number
          model?: string
          paused_reason?: string | null
          price_input_per_mtok?: number
          price_output_per_mtok?: number
          provider?: string
          retention_days?: number
          updated_at?: string
        }
        Update: {
          abuse_threshold?: number
          alert_from_level?: string
          analyze_comments?: boolean
          analyze_messages?: boolean
          daily_request_limit?: number
          enabled?: boolean
          endpoint_url?: string | null
          hide_from_level?: string
          id?: number
          model?: string
          paused_reason?: string | null
          price_input_per_mtok?: number
          price_output_per_mtok?: number
          provider?: string
          retention_days?: number
          updated_at?: string
        }
        Relationships: []
      }
      ai_notification_dispatch: {
        Row: {
          clicked_at: string | null
          id: string
          opened_at: string | null
          payload: NonNullable<Json>
          reason: string | null
          sent_at: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          clicked_at?: string | null
          id?: string
          opened_at?: string | null
          payload: NonNullable<Json>
          reason?: string | null
          sent_at?: string
          user_id: string
        }
        Update: {
          clicked_at?: string | null
          id?: string
          opened_at?: string | null
          payload?: NonNullable<Json>
          reason?: string | null
          sent_at?: string
          user_id?: string
        }
        Relationships: []
      }
      ai_notification_feedback: {
        Row: {
          at: string
          dispatch_id: string | null
          event: string
          id: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          at?: string
          dispatch_id?: string | null
          event: string
          id?: string
          user_id: string
        }
        Update: {
          at?: string
          dispatch_id?: string | null
          event?: string
          id?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "ai_notification_feedback_dispatch_id_fkey"
            columns: ["dispatch_id"]
            isOneToOne: false
            referencedRelation: "ai_notification_dispatch"
            referencedColumns: ["id"]
          },
        ]
      }
      ai_suggestions: {
        Row: {
          agent: string
          applied_at: string | null
          apply_error: string | null
          auto_apply: boolean
          created_at: string
          current_value: NonNullable<Json>
          entity_id: string | null
          entity_label: string | null
          entity_type: string
          id: string
          issues: NonNullable<Json>
          level: number
          needs_approval: boolean
          reason: string | null
          reviewed_at: string | null
          reviewed_by: string | null
          sales_potential: string | null
          seo_score: number | null
          status: string
          suggested_value: NonNullable<Json>
        }
        ComputedFields: never
        Insert: {
          agent: string
          applied_at?: string | null
          apply_error?: string | null
          auto_apply?: boolean
          created_at?: string
          current_value?: NonNullable<Json>
          entity_id?: string | null
          entity_label?: string | null
          entity_type: string
          id?: string
          issues?: NonNullable<Json>
          level?: number
          needs_approval?: boolean
          reason?: string | null
          reviewed_at?: string | null
          reviewed_by?: string | null
          sales_potential?: string | null
          seo_score?: number | null
          status?: string
          suggested_value?: NonNullable<Json>
        }
        Update: {
          agent?: string
          applied_at?: string | null
          apply_error?: string | null
          auto_apply?: boolean
          created_at?: string
          current_value?: NonNullable<Json>
          entity_id?: string | null
          entity_label?: string | null
          entity_type?: string
          id?: string
          issues?: NonNullable<Json>
          level?: number
          needs_approval?: boolean
          reason?: string | null
          reviewed_at?: string | null
          reviewed_by?: string | null
          sales_potential?: string | null
          seo_score?: number | null
          status?: string
          suggested_value?: NonNullable<Json>
        }
        Relationships: []
      }
      app_secrets: {
        Row: {
          key: string
          updated_at: string
          value: NonNullable<Json>
        }
        ComputedFields: never
        Insert: {
          key: string
          updated_at?: string
          value: NonNullable<Json>
        }
        Update: {
          key?: string
          updated_at?: string
          value?: NonNullable<Json>
        }
        Relationships: []
      }
      banners: {
        Row: {
          created_at: string
          created_by: string | null
          ends_at: string | null
          id: string
          is_active: boolean
          link_url: string | null
          media_url: string
          sort_order: number
          starts_at: string | null
          subtitle: string | null
          title: string | null
          type: string
          updated_at: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          created_by?: string | null
          ends_at?: string | null
          id?: string
          is_active?: boolean
          link_url?: string | null
          media_url: string
          sort_order?: number
          starts_at?: string | null
          subtitle?: string | null
          title?: string | null
          type?: string
          updated_at?: string
        }
        Update: {
          created_at?: string
          created_by?: string | null
          ends_at?: string | null
          id?: string
          is_active?: boolean
          link_url?: string | null
          media_url?: string
          sort_order?: number
          starts_at?: string | null
          subtitle?: string | null
          title?: string | null
          type?: string
          updated_at?: string
        }
        Relationships: []
      }
      blocked_users: {
        Row: {
          blocked_id: string
          blocker_id: string
          created_at: string
          id: string
        }
        ComputedFields: never
        Insert: {
          blocked_id: string
          blocker_id: string
          created_at?: string
          id?: string
        }
        Update: {
          blocked_id?: string
          blocker_id?: string
          created_at?: string
          id?: string
        }
        Relationships: []
      }
      categories: {
        Row: {
          created_at: string
          icon: string | null
          id: string
          name: string
          slug: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          icon?: string | null
          id?: string
          name: string
          slug: string
        }
        Update: {
          created_at?: string
          icon?: string | null
          id?: string
          name?: string
          slug?: string
        }
        Relationships: []
      }
      chat_conversation_moderation: {
        Row: {
          conversation_id: string
          paused_until: string | null
          reason: string | null
          updated_at: string
        }
        ComputedFields: never
        Insert: {
          conversation_id: string
          paused_until?: string | null
          reason?: string | null
          updated_at?: string
        }
        Update: {
          conversation_id?: string
          paused_until?: string | null
          reason?: string | null
          updated_at?: string
        }
        Relationships: [
          {
            foreignKeyName: "chat_conversation_moderation_conversation_id_fkey"
            columns: ["conversation_id"]
            isOneToOne: true
            referencedRelation: "conversations"
            referencedColumns: ["id"]
          },
        ]
      }
      chat_stories: {
        Row: {
          created_at: string
          duration_ms: number
          expires_at: string
          id: string
          media_path: string
          media_type: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          duration_ms?: number
          expires_at?: string
          id?: string
          media_path: string
          media_type: string
          user_id: string
        }
        Update: {
          created_at?: string
          duration_ms?: number
          expires_at?: string
          id?: string
          media_path?: string
          media_type?: string
          user_id?: string
        }
        Relationships: []
      }
      chat_story_views: {
        Row: {
          story_id: string
          viewed_at: string
          viewer_id: string
        }
        ComputedFields: never
        Insert: {
          story_id: string
          viewed_at?: string
          viewer_id: string
        }
        Update: {
          story_id?: string
          viewed_at?: string
          viewer_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "chat_story_views_story_id_fkey"
            columns: ["story_id"]
            isOneToOne: false
            referencedRelation: "chat_stories"
            referencedColumns: ["id"]
          },
        ]
      }
      chat_typing_state: {
        Row: {
          conversation_id: string
          typing_until: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          conversation_id: string
          typing_until?: string
          user_id: string
        }
        Update: {
          conversation_id?: string
          typing_until?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "chat_typing_state_conversation_id_fkey"
            columns: ["conversation_id"]
            isOneToOne: false
            referencedRelation: "conversations"
            referencedColumns: ["id"]
          },
        ]
      }
      chat_user_moderation: {
        Row: {
          cooldown_until: string | null
          last_offense_at: string | null
          offense_count: number
          updated_at: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          cooldown_until?: string | null
          last_offense_at?: string | null
          offense_count?: number
          updated_at?: string
          user_id: string
        }
        Update: {
          cooldown_until?: string | null
          last_offense_at?: string | null
          offense_count?: number
          updated_at?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "chat_user_moderation_user_id_fkey"
            columns: ["user_id"]
            isOneToOne: true
            referencedRelation: "profiles"
            referencedColumns: ["id"]
          },
        ]
      }
      content_settings: {
        Row: {
          id: string
          key: string
          updated_at: string | null
          value: NonNullable<Json>
        }
        ComputedFields: never
        Insert: {
          id?: string
          key: string
          updated_at?: string | null
          value: NonNullable<Json>
        }
        Update: {
          id?: string
          key?: string
          updated_at?: string | null
          value?: NonNullable<Json>
        }
        Relationships: []
      }
      conversation_reports: {
        Row: {
          conversation_id: string
          created_at: string
          id: string
          reason: string
          reporter_id: string
        }
        ComputedFields: never
        Insert: {
          conversation_id: string
          created_at?: string
          id?: string
          reason: string
          reporter_id: string
        }
        Update: {
          conversation_id?: string
          created_at?: string
          id?: string
          reason?: string
          reporter_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "conversation_reports_conversation_id_fkey"
            columns: ["conversation_id"]
            isOneToOne: false
            referencedRelation: "conversations"
            referencedColumns: ["id"]
          },
        ]
      }
      conversations: {
        Row: {
          created_at: string
          id: string
          last_message_at: string
          last_message_preview: string | null
          last_message_sender: string | null
          moderation_locked: boolean
          pinned_by_a: boolean
          pinned_by_b: boolean
          requested_by: string
          status: string
          unread_a: number
          unread_b: number
          user_a: string
          user_b: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          id?: string
          last_message_at?: string
          last_message_preview?: string | null
          last_message_sender?: string | null
          moderation_locked?: boolean
          pinned_by_a?: boolean
          pinned_by_b?: boolean
          requested_by: string
          status?: string
          unread_a?: number
          unread_b?: number
          user_a: string
          user_b: string
        }
        Update: {
          created_at?: string
          id?: string
          last_message_at?: string
          last_message_preview?: string | null
          last_message_sender?: string | null
          moderation_locked?: boolean
          pinned_by_a?: boolean
          pinned_by_b?: boolean
          requested_by?: string
          status?: string
          unread_a?: number
          unread_b?: number
          user_a?: string
          user_b?: string
        }
        Relationships: []
      }
      didit_verification_sessions: {
        Row: {
          completed_at: string | null
          created_at: string
          environment: string | null
          progressive_attempt_id: string | null
          session_id: string
          status: string
          updated_at: string
          user_id: string
          workflow_id: string | null
        }
        ComputedFields: never
        Insert: {
          completed_at?: string | null
          created_at?: string
          environment?: string | null
          progressive_attempt_id?: string | null
          session_id: string
          status?: string
          updated_at?: string
          user_id: string
          workflow_id?: string | null
        }
        Update: {
          completed_at?: string | null
          created_at?: string
          environment?: string | null
          progressive_attempt_id?: string | null
          session_id?: string
          status?: string
          updated_at?: string
          user_id?: string
          workflow_id?: string | null
        }
        Relationships: []
      }
      didit_webhook_events: {
        Row: {
          attempts: number
          decision_sha256: string | null
          environment: string | null
          event_id: string
          first_received_at: string
          last_error: string | null
          last_received_at: string
          payload_sha256: string
          processed_at: string | null
          session_id: string | null
          state: string
          status: string | null
          user_id: string | null
          webhook_type: string
        }
        ComputedFields: never
        Insert: {
          attempts?: number
          decision_sha256?: string | null
          environment?: string | null
          event_id: string
          first_received_at?: string
          last_error?: string | null
          last_received_at?: string
          payload_sha256: string
          processed_at?: string | null
          session_id?: string | null
          state?: string
          status?: string | null
          user_id?: string | null
          webhook_type: string
        }
        Update: {
          attempts?: number
          decision_sha256?: string | null
          environment?: string | null
          event_id?: string
          first_received_at?: string
          last_error?: string | null
          last_received_at?: string
          payload_sha256?: string
          processed_at?: string | null
          session_id?: string | null
          state?: string
          status?: string | null
          user_id?: string | null
          webhook_type?: string
        }
        Relationships: []
      }
      extra_slot_requests: {
        Row: {
          created_at: string
          id: string
          notes: string | null
          payment_method: string
          qty: number
          resolved_at: string | null
          resolved_by: string | null
          status: string
          total_brl: number
          unit_price_brl: number
          updated_at: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          id?: string
          notes?: string | null
          payment_method: string
          qty: number
          resolved_at?: string | null
          resolved_by?: string | null
          status?: string
          total_brl: number
          unit_price_brl?: number
          updated_at?: string
          user_id: string
        }
        Update: {
          created_at?: string
          id?: string
          notes?: string | null
          payment_method?: string
          qty?: number
          resolved_at?: string | null
          resolved_by?: string | null
          status?: string
          total_brl?: number
          unit_price_brl?: number
          updated_at?: string
          user_id?: string
        }
        Relationships: []
      }
      favorites: {
        Row: {
          created_at: string
          product_id: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          product_id: string
          user_id: string
        }
        Update: {
          created_at?: string
          product_id?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "favorites_product_id_fkey"
            columns: ["product_id"]
            isOneToOne: false
            referencedRelation: "products"
            referencedColumns: ["id"]
          },
        ]
      }
      feature_usage: {
        Row: {
          created_at: string
          feature_key: string
          id: string
          last_used_at: string | null
          period_start: string
          ref_id: string | null
          updated_at: string
          used_count: number
          user_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          feature_key: string
          id?: string
          last_used_at?: string | null
          period_start: string
          ref_id?: string | null
          updated_at?: string
          used_count?: number
          user_id: string
        }
        Update: {
          created_at?: string
          feature_key?: string
          id?: string
          last_used_at?: string | null
          period_start?: string
          ref_id?: string | null
          updated_at?: string
          used_count?: number
          user_id?: string
        }
        Relationships: []
      }
      gift_deploy_rate_limits: {
        Row: {
          bucket: string
          request_count: number
          window_started_at: string
        }
        ComputedFields: never
        Insert: {
          bucket: string
          request_count: number
          window_started_at: string
        }
        Update: {
          bucket?: string
          request_count?: number
          window_started_at?: string
        }
        Relationships: []
      }
      gift_publication_operations: {
        Row: {
          created_at: string
          details: NonNullable<Json>
          gift_id: string | null
          gift_slug: string | null
          http_status: number
          id: string
          object_path: string | null
          operation: string
          outcome: string
          request_id: string
          version: number | null
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          details?: NonNullable<Json>
          gift_id?: string | null
          gift_slug?: string | null
          http_status: number
          id?: string
          object_path?: string | null
          operation: string
          outcome: string
          request_id?: string
          version?: number | null
        }
        Update: {
          created_at?: string
          details?: NonNullable<Json>
          gift_id?: string | null
          gift_slug?: string | null
          http_status?: number
          id?: string
          object_path?: string | null
          operation?: string
          outcome?: string
          request_id?: string
          version?: number | null
        }
        Relationships: []
      }
      home_slots: {
        Row: {
          created_at: string | null
          id: string
          is_active: boolean | null
          link_url: string | null
          media_url: string
          slot_type: string
          sort_order: number | null
          title: string | null
          updated_at: string | null
        }
        ComputedFields: never
        Insert: {
          created_at?: string | null
          id?: string
          is_active?: boolean | null
          link_url?: string | null
          media_url: string
          slot_type: string
          sort_order?: number | null
          title?: string | null
          updated_at?: string | null
        }
        Update: {
          created_at?: string | null
          id?: string
          is_active?: boolean | null
          link_url?: string | null
          media_url?: string
          slot_type?: string
          sort_order?: number | null
          title?: string | null
          updated_at?: string | null
        }
        Relationships: []
      }
      live_chat_messages: {
        Row: {
          created_at: string
          id: string
          live_id: string
          message: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          id?: string
          live_id: string
          message: string
          user_id: string
        }
        Update: {
          created_at?: string
          id?: string
          live_id?: string
          message?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "live_chat_messages_live_id_fkey"
            columns: ["live_id"]
            isOneToOne: false
            referencedRelation: "lives"
            referencedColumns: ["id"]
          },
        ]
      }
      live_gift_requests: {
        Row: {
          created_at: string
          gift_id: string
          legacy: boolean
          live_id: string
          quantity: number
          request_id: string
          send_id: string
          sender_id: string
          unit_cost: number
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          gift_id: string
          legacy: boolean
          live_id: string
          quantity: number
          request_id: string
          send_id: string
          sender_id: string
          unit_cost: number
        }
        Update: {
          created_at?: string
          gift_id?: string
          legacy?: boolean
          live_id?: string
          quantity?: number
          request_id?: string
          send_id?: string
          sender_id?: string
          unit_cost?: number
        }
        Relationships: []
      }
      live_gift_sends: {
        Row: {
          created_at: string
          gift_id: string
          id: string
          live_id: string
          quantity: number
          sender_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          gift_id: string
          id?: string
          live_id: string
          quantity?: number
          sender_id: string
        }
        Update: {
          created_at?: string
          gift_id?: string
          id?: string
          live_id?: string
          quantity?: number
          sender_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "live_gift_sends_gift_id_fkey"
            columns: ["gift_id"]
            isOneToOne: false
            referencedRelation: "live_gifts"
            referencedColumns: ["id"]
          },
          {
            foreignKeyName: "live_gift_sends_live_id_fkey"
            columns: ["live_id"]
            isOneToOne: false
            referencedRelation: "lives"
            referencedColumns: ["id"]
          },
        ]
      }
      live_gifts: {
        Row: {
          cost_points: number
          created_at: string
          emoji: string | null
          id: string
          image_url: string | null
          is_active: boolean
          name: string
          sort_order: number
          updated_at: string
          video_url: string | null
        }
        ComputedFields: never
        Insert: {
          cost_points?: number
          created_at?: string
          emoji?: string | null
          id?: string
          image_url?: string | null
          is_active?: boolean
          name: string
          sort_order?: number
          updated_at?: string
          video_url?: string | null
        }
        Update: {
          cost_points?: number
          created_at?: string
          emoji?: string | null
          id?: string
          image_url?: string | null
          is_active?: boolean
          name?: string
          sort_order?: number
          updated_at?: string
          video_url?: string | null
        }
        Relationships: []
      }
      live_viewers: {
        Row: {
          joined_at: string
          live_id: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          joined_at?: string
          live_id: string
          user_id: string
        }
        Update: {
          joined_at?: string
          live_id?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "live_viewers_live_id_fkey"
            columns: ["live_id"]
            isOneToOne: false
            referencedRelation: "lives"
            referencedColumns: ["id"]
          },
        ]
      }
      lives: {
        Row: {
          channel: string
          cover_url: string | null
          created_at: string
          ended_at: string | null
          host_id: string
          id: string
          is_live: boolean
          peak_viewers: number
          started_at: string
          title: string | null
          total_likes: number
          viewers_count: number
        }
        ComputedFields: never
        Insert: {
          channel: string
          cover_url?: string | null
          created_at?: string
          ended_at?: string | null
          host_id: string
          id?: string
          is_live?: boolean
          peak_viewers?: number
          started_at?: string
          title?: string | null
          total_likes?: number
          viewers_count?: number
        }
        Update: {
          channel?: string
          cover_url?: string | null
          created_at?: string
          ended_at?: string | null
          host_id?: string
          id?: string
          is_live?: boolean
          peak_viewers?: number
          started_at?: string
          title?: string | null
          total_likes?: number
          viewers_count?: number
        }
        Relationships: []
      }
      lost_clicks_cache: {
        Row: {
          cliques_perdidos: number
          comissao_perdida: number
          id: string
          mes_referencia: string
          product_id: string
          updated_at: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          cliques_perdidos?: number
          comissao_perdida?: number
          id?: string
          mes_referencia: string
          product_id: string
          updated_at?: string
          user_id: string
        }
        Update: {
          cliques_perdidos?: number
          comissao_perdida?: number
          id?: string
          mes_referencia?: string
          product_id?: string
          updated_at?: string
          user_id?: string
        }
        Relationships: []
      }
      message_flags: {
        Row: {
          category: string
          conversation_id: string
          created_at: string
          id: string
          message_id: string
          reason: string | null
          reviewed: boolean
          sender_id: string
          severity: string
        }
        ComputedFields: never
        Insert: {
          category: string
          conversation_id: string
          created_at?: string
          id?: string
          message_id: string
          reason?: string | null
          reviewed?: boolean
          sender_id: string
          severity: string
        }
        Update: {
          category?: string
          conversation_id?: string
          created_at?: string
          id?: string
          message_id?: string
          reason?: string | null
          reviewed?: boolean
          sender_id?: string
          severity?: string
        }
        Relationships: [
          {
            foreignKeyName: "message_flags_conversation_id_fkey"
            columns: ["conversation_id"]
            isOneToOne: false
            referencedRelation: "conversations"
            referencedColumns: ["id"]
          },
          {
            foreignKeyName: "message_flags_message_id_fkey"
            columns: ["message_id"]
            isOneToOne: false
            referencedRelation: "messages"
            referencedColumns: ["id"]
          },
        ]
      }
      message_likes: {
        Row: {
          created_at: string
          message_id: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          message_id: string
          user_id: string
        }
        Update: {
          created_at?: string
          message_id?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "message_likes_message_id_fkey"
            columns: ["message_id"]
            isOneToOne: false
            referencedRelation: "messages"
            referencedColumns: ["id"]
          },
          {
            foreignKeyName: "message_likes_user_id_fkey"
            columns: ["user_id"]
            isOneToOne: false
            referencedRelation: "profiles"
            referencedColumns: ["id"]
          },
        ]
      }
      message_reactions: {
        Row: {
          created_at: string
          emoji: string
          id: string
          message_id: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          emoji: string
          id?: string
          message_id: string
          user_id: string
        }
        Update: {
          created_at?: string
          emoji?: string
          id?: string
          message_id?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "message_reactions_message_id_fkey"
            columns: ["message_id"]
            isOneToOne: false
            referencedRelation: "messages"
            referencedColumns: ["id"]
          },
        ]
      }
      messages: {
        Row: {
          ai_prechecked: boolean
          attachment_type: string | null
          attachment_url: string | null
          content: string
          conversation_id: string
          created_at: string
          deleted_at: string | null
          delivered_at: string | null
          edited_at: string | null
          flag_reason: string | null
          flag_severity: string | null
          id: string
          is_flagged: boolean
          likes_count: number
          read_at: string | null
          reply_to_id: string | null
          sender_id: string
        }
        ComputedFields: never
        Insert: {
          ai_prechecked?: boolean
          attachment_type?: string | null
          attachment_url?: string | null
          content: string
          conversation_id: string
          created_at?: string
          deleted_at?: string | null
          delivered_at?: string | null
          edited_at?: string | null
          flag_reason?: string | null
          flag_severity?: string | null
          id?: string
          is_flagged?: boolean
          likes_count?: number
          read_at?: string | null
          reply_to_id?: string | null
          sender_id: string
        }
        Update: {
          ai_prechecked?: boolean
          attachment_type?: string | null
          attachment_url?: string | null
          content?: string
          conversation_id?: string
          created_at?: string
          deleted_at?: string | null
          delivered_at?: string | null
          edited_at?: string | null
          flag_reason?: string | null
          flag_severity?: string | null
          id?: string
          is_flagged?: boolean
          likes_count?: number
          read_at?: string | null
          reply_to_id?: string | null
          sender_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "messages_conversation_id_fkey"
            columns: ["conversation_id"]
            isOneToOne: false
            referencedRelation: "conversations"
            referencedColumns: ["id"]
          },
          {
            foreignKeyName: "messages_reply_to_id_fkey"
            columns: ["reply_to_id"]
            isOneToOne: false
            referencedRelation: "messages"
            referencedColumns: ["id"]
          },
        ]
      }
      ml_config: {
        Row: {
          access_token: string | null
          auto_sync: boolean
          client_id: string | null
          client_secret: string | null
          created_at: string
          id: string
          is_active: boolean
          last_sync_at: string | null
          last_tested_at: string | null
          ml_user_name: string | null
          refresh_token: string | null
          token_expires_at: string | null
          updated_at: string
        }
        ComputedFields: never
        Insert: {
          access_token?: string | null
          auto_sync?: boolean
          client_id?: string | null
          client_secret?: string | null
          created_at?: string
          id?: string
          is_active?: boolean
          last_sync_at?: string | null
          last_tested_at?: string | null
          ml_user_name?: string | null
          refresh_token?: string | null
          token_expires_at?: string | null
          updated_at?: string
        }
        Update: {
          access_token?: string | null
          auto_sync?: boolean
          client_id?: string | null
          client_secret?: string | null
          created_at?: string
          id?: string
          is_active?: boolean
          last_sync_at?: string | null
          last_tested_at?: string | null
          ml_user_name?: string | null
          refresh_token?: string | null
          token_expires_at?: string | null
          updated_at?: string
        }
        Relationships: []
      }
      ml_integration: {
        Row: {
          access_token: string | null
          connected_at: string | null
          created_at: string
          expires_at: string | null
          id: string
          last_error: string | null
          ml_nickname: string | null
          ml_user_id: string | null
          refresh_token: string | null
          status: string
          updated_at: string
        }
        ComputedFields: never
        Insert: {
          access_token?: string | null
          connected_at?: string | null
          created_at?: string
          expires_at?: string | null
          id?: string
          last_error?: string | null
          ml_nickname?: string | null
          ml_user_id?: string | null
          refresh_token?: string | null
          status?: string
          updated_at?: string
        }
        Update: {
          access_token?: string | null
          connected_at?: string | null
          created_at?: string
          expires_at?: string | null
          id?: string
          last_error?: string | null
          ml_nickname?: string | null
          ml_user_id?: string | null
          refresh_token?: string | null
          status?: string
          updated_at?: string
        }
        Relationships: []
      }
      ml_products: {
        Row: {
          affiliate_link: string
          attributes: NonNullable<Json>
          availability: boolean
          created_at: string
          current_price: number
          description: string | null
          discount_percentage: number | null
          free_shipping: boolean
          id: string
          images: NonNullable<Json>
          last_updated: string
          ml_item_id: string
          moderation_disabled: boolean
          original_affiliate_url: string | null
          original_price: number | null
          quantity: number
          rating_average: number | null
          rating_count: number | null
          reviews: NonNullable<Json>
          slot_number: number
          sold_quantity: number
          thumbnail: string | null
          title: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          affiliate_link: string
          attributes?: NonNullable<Json>
          availability?: boolean
          created_at?: string
          current_price: number
          description?: string | null
          discount_percentage?: number | null
          free_shipping?: boolean
          id?: string
          images?: NonNullable<Json>
          last_updated?: string
          ml_item_id: string
          moderation_disabled?: boolean
          original_affiliate_url?: string | null
          original_price?: number | null
          quantity?: number
          rating_average?: number | null
          rating_count?: number | null
          reviews?: NonNullable<Json>
          slot_number: number
          sold_quantity?: number
          thumbnail?: string | null
          title: string
          user_id: string
        }
        Update: {
          affiliate_link?: string
          attributes?: NonNullable<Json>
          availability?: boolean
          created_at?: string
          current_price?: number
          description?: string | null
          discount_percentage?: number | null
          free_shipping?: boolean
          id?: string
          images?: NonNullable<Json>
          last_updated?: string
          ml_item_id?: string
          moderation_disabled?: boolean
          original_affiliate_url?: string | null
          original_price?: number | null
          quantity?: number
          rating_average?: number | null
          rating_count?: number | null
          reviews?: NonNullable<Json>
          slot_number?: number
          sold_quantity?: number
          thumbnail?: string | null
          title?: string
          user_id?: string
        }
        Relationships: []
      }
      moderation_audit: {
        Row: {
          action: string
          actor_id: string
          created_at: string
          id: string
          reason: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          action: string
          actor_id: string
          created_at?: string
          id?: string
          reason?: string
          user_id: string
        }
        Update: {
          action?: string
          actor_id?: string
          created_at?: string
          id?: string
          reason?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "moderation_audit_user_id_fkey"
            columns: ["user_id"]
            isOneToOne: false
            referencedRelation: "profiles"
            referencedColumns: ["id"]
          },
        ]
      }
      monthly_performance: {
        Row: {
          cliques_perdidos: number
          cliques_recebidos: number
          comissao_estimada: number
          comissao_perdida: number
          id: string
          mes_referencia: string
          posicao_media: number
          updated_at: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          cliques_perdidos?: number
          cliques_recebidos?: number
          comissao_estimada?: number
          comissao_perdida?: number
          id?: string
          mes_referencia: string
          posicao_media?: number
          updated_at?: string
          user_id: string
        }
        Update: {
          cliques_perdidos?: number
          cliques_recebidos?: number
          comissao_estimada?: number
          comissao_perdida?: number
          id?: string
          mes_referencia?: string
          posicao_media?: number
          updated_at?: string
          user_id?: string
        }
        Relationships: []
      }
      notification_preferences: {
        Row: {
          allow_price_alerts: boolean
          allow_promo: boolean
          updated_at: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          allow_price_alerts?: boolean
          allow_promo?: boolean
          updated_at?: string
          user_id: string
        }
        Update: {
          allow_price_alerts?: boolean
          allow_promo?: boolean
          updated_at?: string
          user_id?: string
        }
        Relationships: []
      }
      notification_user_states: {
        Row: {
          created_at: string
          dismissed_at: string | null
          notification_id: string
          read_at: string | null
          user_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          dismissed_at?: string | null
          notification_id: string
          read_at?: string | null
          user_id: string
        }
        Update: {
          created_at?: string
          dismissed_at?: string | null
          notification_id?: string
          read_at?: string | null
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "notification_user_states_notification_id_fkey"
            columns: ["notification_id"]
            isOneToOne: false
            referencedRelation: "notifications"
            referencedColumns: ["id"]
          },
        ]
      }
      notifications: {
        Row: {
          actor_id: string | null
          body: string | null
          count: number
          created_at: string
          expires_at: string | null
          group_key: string | null
          id: string
          is_active: boolean
          is_system_protected: boolean | null
          link: string | null
          product_id: string | null
          read_at: string | null
          title: string
          type: Database["public"]["Enums"]["notification_type"]
          user_id: string | null
        }
        ComputedFields: never
        Insert: {
          actor_id?: string | null
          body?: string | null
          count?: number
          created_at?: string
          expires_at?: string | null
          group_key?: string | null
          id?: string
          is_active?: boolean
          is_system_protected?: boolean | null
          link?: string | null
          product_id?: string | null
          read_at?: string | null
          title: string
          type?: Database["public"]["Enums"]["notification_type"]
          user_id?: string | null
        }
        Update: {
          actor_id?: string | null
          body?: string | null
          count?: number
          created_at?: string
          expires_at?: string | null
          group_key?: string | null
          id?: string
          is_active?: boolean
          is_system_protected?: boolean | null
          link?: string | null
          product_id?: string | null
          read_at?: string | null
          title?: string
          type?: Database["public"]["Enums"]["notification_type"]
          user_id?: string | null
        }
        Relationships: [
          {
            foreignKeyName: "notifications_actor_id_fkey"
            columns: ["actor_id"]
            isOneToOne: false
            referencedRelation: "profiles"
            referencedColumns: ["id"]
          },
        ]
      }
      plan_features: {
        Row: {
          created_at: string
          description: string | null
          is_active: boolean
          key: string
          limit_period: string | null
          limit_value: number | null
          min_tier: number
          name: string
          sort_order: number
          updated_at: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          description?: string | null
          is_active?: boolean
          key: string
          limit_period?: string | null
          limit_value?: number | null
          min_tier?: number
          name: string
          sort_order?: number
          updated_at?: string
        }
        Update: {
          created_at?: string
          description?: string | null
          is_active?: boolean
          key?: string
          limit_period?: string | null
          limit_value?: number | null
          min_tier?: number
          name?: string
          sort_order?: number
          updated_at?: string
        }
        Relationships: []
      }
      plan_purchase_requests: {
        Row: {
          created_at: string
          id: string
          notes: string | null
          plan_id: string
          resolved_at: string | null
          resolved_by: string | null
          status: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          id?: string
          notes?: string | null
          plan_id: string
          resolved_at?: string | null
          resolved_by?: string | null
          status?: string
          user_id: string
        }
        Update: {
          created_at?: string
          id?: string
          notes?: string | null
          plan_id?: string
          resolved_at?: string | null
          resolved_by?: string | null
          status?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "plan_purchase_requests_plan_id_fkey"
            columns: ["plan_id"]
            isOneToOne: false
            referencedRelation: "subscription_plans"
            referencedColumns: ["id"]
          },
        ]
      }
      point_transactions: {
        Row: {
          created_at: string
          delta: number
          id: string
          reason: string
          ref_id: string | null
          user_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          delta: number
          id?: string
          reason: string
          ref_id?: string | null
          user_id: string
        }
        Update: {
          created_at?: string
          delta?: number
          id?: string
          reason?: string
          ref_id?: string | null
          user_id?: string
        }
        Relationships: []
      }
      price_history: {
        Row: {
          id: string
          price: number
          product_id: string
          recorded_at: string
        }
        ComputedFields: never
        Insert: {
          id?: string
          price: number
          product_id: string
          recorded_at?: string
        }
        Update: {
          id?: string
          price?: number
          product_id?: string
          recorded_at?: string
        }
        Relationships: []
      }
      product_boosts: {
        Row: {
          created_at: string
          ends_at: string
          id: string
          kind: string
          product_id: string
          source: string
          starts_at: string
          updated_at: string
          user_id: string
          weight: number
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          ends_at: string
          id?: string
          kind?: string
          product_id: string
          source?: string
          starts_at?: string
          updated_at?: string
          user_id: string
          weight?: number
        }
        Update: {
          created_at?: string
          ends_at?: string
          id?: string
          kind?: string
          product_id?: string
          source?: string
          starts_at?: string
          updated_at?: string
          user_id?: string
          weight?: number
        }
        Relationships: [
          {
            foreignKeyName: "product_boosts_product_id_fkey"
            columns: ["product_id"]
            isOneToOne: false
            referencedRelation: "products"
            referencedColumns: ["id"]
          },
        ]
      }
      product_clicks: {
        Row: {
          clicked_at: string
          clicked_day: string
          id: string
          product_id: string
          store_name: string
          user_id: string | null
          visitor_key: string | null
        }
        ComputedFields: never
        Insert: {
          clicked_at?: string
          clicked_day?: string
          id?: string
          product_id: string
          store_name: string
          user_id?: string | null
          visitor_key?: string | null
        }
        Update: {
          clicked_at?: string
          clicked_day?: string
          id?: string
          product_id?: string
          store_name?: string
          user_id?: string | null
          visitor_key?: string | null
        }
        Relationships: [
          {
            foreignKeyName: "product_clicks_product_id_fkey"
            columns: ["product_id"]
            isOneToOne: false
            referencedRelation: "products"
            referencedColumns: ["id"]
          },
        ]
      }
      product_comment_likes: {
        Row: {
          comment_id: string
          created_at: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          comment_id: string
          created_at?: string
          user_id: string
        }
        Update: {
          comment_id?: string
          created_at?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "product_comment_likes_comment_id_fkey"
            columns: ["comment_id"]
            isOneToOne: false
            referencedRelation: "product_comments"
            referencedColumns: ["id"]
          },
        ]
      }
      product_comments: {
        Row: {
          ai_hidden: boolean
          content: string
          created_at: string
          edited_at: string | null
          id: string
          image_url: string | null
          is_promoted: boolean | null
          likes_count: number | null
          parent_id: string | null
          product_id: string
          rating: number | null
          updated_at: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          ai_hidden?: boolean
          content: string
          created_at?: string
          edited_at?: string | null
          id?: string
          image_url?: string | null
          is_promoted?: boolean | null
          likes_count?: number | null
          parent_id?: string | null
          product_id: string
          rating?: number | null
          updated_at?: string
          user_id: string
        }
        Update: {
          ai_hidden?: boolean
          content?: string
          created_at?: string
          edited_at?: string | null
          id?: string
          image_url?: string | null
          is_promoted?: boolean | null
          likes_count?: number | null
          parent_id?: string | null
          product_id?: string
          rating?: number | null
          updated_at?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "product_comments_parent_id_fkey"
            columns: ["parent_id"]
            isOneToOne: false
            referencedRelation: "product_comments"
            referencedColumns: ["id"]
          },
          {
            foreignKeyName: "product_comments_product_id_fkey"
            columns: ["product_id"]
            isOneToOne: false
            referencedRelation: "products"
            referencedColumns: ["id"]
          },
        ]
      }
      product_offers: {
        Row: {
          created_at: string
          currency: string
          id: string
          last_checked_at: string
          price: number | null
          product_id: string
          store: string
          updated_at: string
          url: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          currency?: string
          id?: string
          last_checked_at?: string
          price?: number | null
          product_id: string
          store: string
          updated_at?: string
          url: string
        }
        Update: {
          created_at?: string
          currency?: string
          id?: string
          last_checked_at?: string
          price?: number | null
          product_id?: string
          store?: string
          updated_at?: string
          url?: string
        }
        Relationships: [
          {
            foreignKeyName: "product_offers_product_id_fkey"
            columns: ["product_id"]
            isOneToOne: false
            referencedRelation: "products"
            referencedColumns: ["id"]
          },
        ]
      }
      product_photo_likes: {
        Row: {
          created_at: string
          photo_id: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          photo_id: string
          user_id: string
        }
        Update: {
          created_at?: string
          photo_id?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "product_photo_likes_photo_id_fkey"
            columns: ["photo_id"]
            isOneToOne: false
            referencedRelation: "product_photos"
            referencedColumns: ["id"]
          },
        ]
      }
      product_photos: {
        Row: {
          caption: string | null
          created_at: string
          id: string
          image_url: string
          likes_count: number
          product_id: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          caption?: string | null
          created_at?: string
          id?: string
          image_url: string
          likes_count?: number
          product_id: string
          user_id: string
        }
        Update: {
          caption?: string | null
          created_at?: string
          id?: string
          image_url?: string
          likes_count?: number
          product_id?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "product_photos_product_id_fkey"
            columns: ["product_id"]
            isOneToOne: false
            referencedRelation: "products"
            referencedColumns: ["id"]
          },
        ]
      }
      product_ratings: {
        Row: {
          created_at: string
          id: string
          product_id: string
          rating: number
          updated_at: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          id?: string
          product_id: string
          rating: number
          updated_at?: string
          user_id: string
        }
        Update: {
          created_at?: string
          id?: string
          product_id?: string
          rating?: number
          updated_at?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "product_ratings_product_id_fkey"
            columns: ["product_id"]
            isOneToOne: false
            referencedRelation: "products"
            referencedColumns: ["id"]
          },
        ]
      }
      product_views: {
        Row: {
          id: string
          product_id: string
          user_id: string | null
          viewed_at: string
          viewed_day: string
          visitor_key: string | null
        }
        ComputedFields: never
        Insert: {
          id?: string
          product_id: string
          user_id?: string | null
          viewed_at?: string
          viewed_day?: string
          visitor_key?: string | null
        }
        Update: {
          id?: string
          product_id?: string
          user_id?: string | null
          viewed_at?: string
          viewed_day?: string
          visitor_key?: string | null
        }
        Relationships: []
      }
      products: {
        Row: {
          affiliate_url: string
          category_id: string | null
          created_at: string
          created_by: string | null
          currency: string
          description: string | null
          discount_percentage: number | null
          free_shipping: boolean | null
          id: string
          image_url: string | null
          images: string[] | null
          moderation_disabled: boolean
          old_price: number | null
          original_affiliate_url: string | null
          price: number | null
          priority_tier: number
          source_url: string | null
          title: string
          updated_at: string
        }
        ComputedFields: never
        Insert: {
          affiliate_url: string
          category_id?: string | null
          created_at?: string
          created_by?: string | null
          currency?: string
          description?: string | null
          discount_percentage?: number | null
          free_shipping?: boolean | null
          id?: string
          image_url?: string | null
          images?: string[] | null
          moderation_disabled?: boolean
          old_price?: number | null
          original_affiliate_url?: string | null
          price?: number | null
          priority_tier?: number
          source_url?: string | null
          title: string
          updated_at?: string
        }
        Update: {
          affiliate_url?: string
          category_id?: string | null
          created_at?: string
          created_by?: string | null
          currency?: string
          description?: string | null
          discount_percentage?: number | null
          free_shipping?: boolean | null
          id?: string
          image_url?: string | null
          images?: string[] | null
          moderation_disabled?: boolean
          old_price?: number | null
          original_affiliate_url?: string | null
          price?: number | null
          priority_tier?: number
          source_url?: string | null
          title?: string
          updated_at?: string
        }
        Relationships: [
          {
            foreignKeyName: "products_category_id_fkey"
            columns: ["category_id"]
            isOneToOne: false
            referencedRelation: "categories"
            referencedColumns: ["id"]
          },
        ]
      }
      profile_cover_audio_visits: {
        Row: {
          first_visit_at: string
          profile_id: string
          viewer_id: string
        }
        ComputedFields: never
        Insert: {
          first_visit_at?: string
          profile_id: string
          viewer_id: string
        }
        Update: {
          first_visit_at?: string
          profile_id?: string
          viewer_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "profile_cover_audio_visits_profile_id_fkey"
            columns: ["profile_id"]
            isOneToOne: false
            referencedRelation: "profiles"
            referencedColumns: ["id"]
          },
          {
            foreignKeyName: "profile_cover_audio_visits_viewer_id_fkey"
            columns: ["viewer_id"]
            isOneToOne: false
            referencedRelation: "profiles"
            referencedColumns: ["id"]
          },
        ]
      }
      profile_cover_object_cleanup: {
        Row: {
          object_path: string
          queued_at: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          object_path: string
          queued_at?: string
          user_id: string
        }
        Update: {
          object_path?: string
          queued_at?: string
          user_id?: string
        }
        Relationships: []
      }
      profile_covers: {
        Row: {
          audio_enabled: boolean
          duration_ms: number | null
          object_path: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          audio_enabled?: boolean
          duration_ms?: number | null
          object_path: string
          user_id: string
        }
        Update: {
          audio_enabled?: boolean
          duration_ms?: number | null
          object_path?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "profile_covers_user_id_fkey"
            columns: ["user_id"]
            isOneToOne: true
            referencedRelation: "profiles"
            referencedColumns: ["id"]
          },
        ]
      }
      profiles: {
        Row: {
          avatar_url: string | null
          beneficio_streak: string | null
          bio: string | null
          cep: string | null
          city: string | null
          created_at: string
          display_name: string | null
          fcm_token: string | null
          hide_last_seen: boolean
          id: string
          is_admin: boolean | null
          is_banned: boolean | null
          is_seller: boolean
          last_seen_at: string | null
          live_permission: boolean
          locale: string
          phone: string | null
          posting_paused: boolean
          premium_tutorial_done: boolean
          role: string | null
          social_links: NonNullable<Json>
          state: string | null
          status: string
          streak_atual: number
          streak_maximo: number
          ultimo_acesso: string | null
          updated_at: string
          verification_type: string | null
          welcome_type: string
          welcome_video_url: string | null
        }
        ComputedFields: never
        Insert: {
          avatar_url?: string | null
          beneficio_streak?: string | null
          bio?: string | null
          cep?: string | null
          city?: string | null
          created_at?: string
          display_name?: string | null
          fcm_token?: string | null
          hide_last_seen?: boolean
          id: string
          is_admin?: boolean | null
          is_banned?: boolean | null
          is_seller?: boolean
          last_seen_at?: string | null
          live_permission?: boolean
          locale?: string
          phone?: string | null
          posting_paused?: boolean
          premium_tutorial_done?: boolean
          role?: string | null
          social_links?: NonNullable<Json>
          state?: string | null
          status?: string
          streak_atual?: number
          streak_maximo?: number
          ultimo_acesso?: string | null
          updated_at?: string
          verification_type?: string | null
          welcome_type?: string
          welcome_video_url?: string | null
        }
        Update: {
          avatar_url?: string | null
          beneficio_streak?: string | null
          bio?: string | null
          cep?: string | null
          city?: string | null
          created_at?: string
          display_name?: string | null
          fcm_token?: string | null
          hide_last_seen?: boolean
          id?: string
          is_admin?: boolean | null
          is_banned?: boolean | null
          is_seller?: boolean
          last_seen_at?: string | null
          live_permission?: boolean
          locale?: string
          phone?: string | null
          posting_paused?: boolean
          premium_tutorial_done?: boolean
          role?: string | null
          social_links?: NonNullable<Json>
          state?: string | null
          status?: string
          streak_atual?: number
          streak_maximo?: number
          ultimo_acesso?: string | null
          updated_at?: string
          verification_type?: string | null
          welcome_type?: string
          welcome_video_url?: string | null
        }
        Relationships: []
      }
      profiles_chat: {
        Row: {
          avatar_url: string | null
          bio: string | null
          display_name: string | null
          hide_last_seen: boolean
          id: string
          is_admin: boolean
          last_seen_at: string | null
          verification_type: string | null
        }
        ComputedFields: never
        Insert: {
          avatar_url?: string | null
          bio?: string | null
          display_name?: string | null
          hide_last_seen?: boolean
          id: string
          is_admin?: boolean
          last_seen_at?: string | null
          verification_type?: string | null
        }
        Update: {
          avatar_url?: string | null
          bio?: string | null
          display_name?: string | null
          hide_last_seen?: boolean
          id?: string
          is_admin?: boolean
          last_seen_at?: string | null
          verification_type?: string | null
        }
        Relationships: [
          {
            foreignKeyName: "profiles_chat_id_fkey"
            columns: ["id"]
            isOneToOne: true
            referencedRelation: "profiles"
            referencedColumns: ["id"]
          },
        ]
      }
      profiles_public: {
        Row: {
          avatar_url: string | null
          bio: string | null
          city: string | null
          display_name: string | null
          followers_count: number
          following_count: number
          id: string
          is_admin: boolean
          is_seller: boolean | null
          social_links: Json | null
          state: string | null
          verification_type: string | null
        }
        ComputedFields: never
        Insert: {
          avatar_url?: string | null
          bio?: string | null
          city?: string | null
          display_name?: string | null
          followers_count?: number
          following_count?: number
          id: string
          is_admin?: boolean
          is_seller?: boolean | null
          social_links?: Json | null
          state?: string | null
          verification_type?: string | null
        }
        Update: {
          avatar_url?: string | null
          bio?: string | null
          city?: string | null
          display_name?: string | null
          followers_count?: number
          following_count?: number
          id?: string
          is_admin?: boolean
          is_seller?: boolean | null
          social_links?: Json | null
          state?: string | null
          verification_type?: string | null
        }
        Relationships: [
          {
            foreignKeyName: "profiles_public_id_fkey"
            columns: ["id"]
            isOneToOne: true
            referencedRelation: "profiles"
            referencedColumns: ["id"]
          },
        ]
      }
      push_config: {
        Row: {
          cron_secret: string
          endpoint_url: string
          id: number
        }
        ComputedFields: never
        Insert: {
          cron_secret: string
          endpoint_url: string
          id?: number
        }
        Update: {
          cron_secret?: string
          endpoint_url?: string
          id?: number
        }
        Relationships: []
      }
      push_dispatch_receipts: {
        Row: {
          completed_at: string | null
          created_at: string
          dispatch_key: string
          failed: number
          notification_id: string | null
          sent: number
          status: string
        }
        ComputedFields: never
        Insert: {
          completed_at?: string | null
          created_at?: string
          dispatch_key: string
          failed?: number
          notification_id?: string | null
          sent?: number
          status?: string
        }
        Update: {
          completed_at?: string | null
          created_at?: string
          dispatch_key?: string
          failed?: number
          notification_id?: string | null
          sent?: number
          status?: string
        }
        Relationships: [
          {
            foreignKeyName: "push_dispatch_receipts_notification_id_fkey"
            columns: ["notification_id"]
            isOneToOne: false
            referencedRelation: "notifications"
            referencedColumns: ["id"]
          },
        ]
      }
      secondary_ai_budget_reservations: {
        Row: {
          created_at: string
          request_key: string
          reserved_neurons: number
          utc_day: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          request_key: string
          reserved_neurons: number
          utc_day: string
        }
        Update: {
          created_at?: string
          request_key?: string
          reserved_neurons?: number
          utc_day?: string
        }
        Relationships: []
      }
      secondary_ai_candidates: {
        Row: {
          asset_sha256: string
          candidate: NonNullable<Json>
          created_at: string
          policy_version: string
          video_id: string
        }
        ComputedFields: never
        Insert: {
          asset_sha256: string
          candidate: NonNullable<Json>
          created_at?: string
          policy_version: string
          video_id: string
        }
        Update: {
          asset_sha256?: string
          candidate?: NonNullable<Json>
          created_at?: string
          policy_version?: string
          video_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "secondary_ai_candidates_video_id_fkey"
            columns: ["video_id"]
            isOneToOne: false
            referencedRelation: "social_videos"
            referencedColumns: ["id"]
          },
        ]
      }
      secondary_ai_notification_receipts: {
        Row: {
          created_at: string
          event_key: string
          notification_id: string
          video_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          event_key: string
          notification_id: string
          video_id: string
        }
        Update: {
          created_at?: string
          event_key?: string
          notification_id?: string
          video_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "secondary_ai_notification_receipts_notification_id_fkey"
            columns: ["notification_id"]
            isOneToOne: true
            referencedRelation: "notifications"
            referencedColumns: ["id"]
          },
          {
            foreignKeyName: "secondary_ai_notification_receipts_video_id_fkey"
            columns: ["video_id"]
            isOneToOne: false
            referencedRelation: "social_videos"
            referencedColumns: ["id"]
          },
        ]
      }
      secondary_ai_restricted_media: {
        Row: {
          asset_sha256: string
          created_at: string
          object_key: string
          source_url: string
          video_id: string
        }
        ComputedFields: never
        Insert: {
          asset_sha256: string
          created_at?: string
          object_key: string
          source_url: string
          video_id: string
        }
        Update: {
          asset_sha256?: string
          created_at?: string
          object_key?: string
          source_url?: string
          video_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "secondary_ai_restricted_media_video_id_fkey"
            columns: ["video_id"]
            isOneToOne: true
            referencedRelation: "social_videos"
            referencedColumns: ["id"]
          },
        ]
      }
      secondary_ai_review_jobs: {
        Row: {
          asset_sha256: string
          attempts: number
          candidate: Json | null
          created_at: string
          evidence_revision: string
          frame_count: number
          id: string
          inference_started: boolean
          lease_id: string | null
          lease_until: string | null
          next_attempt_at: string
          policy_version: string
          priority: number
          status: string
          updated_at: string
          video_id: string
        }
        ComputedFields: never
        Insert: {
          asset_sha256: string
          attempts?: number
          candidate?: Json | null
          created_at?: string
          evidence_revision: string
          frame_count: number
          id?: string
          inference_started?: boolean
          lease_id?: string | null
          lease_until?: string | null
          next_attempt_at?: string
          policy_version: string
          priority: number
          status?: string
          updated_at?: string
          video_id: string
        }
        Update: {
          asset_sha256?: string
          attempts?: number
          candidate?: Json | null
          created_at?: string
          evidence_revision?: string
          frame_count?: number
          id?: string
          inference_started?: boolean
          lease_id?: string | null
          lease_until?: string | null
          next_attempt_at?: string
          policy_version?: string
          priority?: number
          status?: string
          updated_at?: string
          video_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "secondary_ai_review_jobs_video_id_fkey"
            columns: ["video_id"]
            isOneToOne: false
            referencedRelation: "social_videos"
            referencedColumns: ["id"]
          },
        ]
      }
      seller_applications: {
        Row: {
          address_proof_url: string | null
          admin_notes: string | null
          bank_data: NonNullable<Json>
          created_at: string
          document_number: string
          document_type: Database["public"]["Enums"]["seller_document_type"]
          document_url: string | null
          full_name: string
          id: string
          payout_data: NonNullable<Json>
          rejection_reason: string | null
          reviewed_at: string | null
          reviewed_by: string | null
          selfie_url: string | null
          status: Database["public"]["Enums"]["seller_application_status"]
          submitted_at: string
          updated_at: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          address_proof_url?: string | null
          admin_notes?: string | null
          bank_data?: NonNullable<Json>
          created_at?: string
          document_number: string
          document_type: Database["public"]["Enums"]["seller_document_type"]
          document_url?: string | null
          full_name: string
          id?: string
          payout_data?: NonNullable<Json>
          rejection_reason?: string | null
          reviewed_at?: string | null
          reviewed_by?: string | null
          selfie_url?: string | null
          status?: Database["public"]["Enums"]["seller_application_status"]
          submitted_at?: string
          updated_at?: string
          user_id: string
        }
        Update: {
          address_proof_url?: string | null
          admin_notes?: string | null
          bank_data?: NonNullable<Json>
          created_at?: string
          document_number?: string
          document_type?: Database["public"]["Enums"]["seller_document_type"]
          document_url?: string | null
          full_name?: string
          id?: string
          payout_data?: NonNullable<Json>
          rejection_reason?: string | null
          reviewed_at?: string | null
          reviewed_by?: string | null
          selfie_url?: string | null
          status?: Database["public"]["Enums"]["seller_application_status"]
          submitted_at?: string
          updated_at?: string
          user_id?: string
        }
        Relationships: []
      }
      site_settings: {
        Row: {
          ads_enabled: boolean | null
          created_at: string
          disabled_regions: string[] | null
          key: string
          updated_at: string
          value: NonNullable<Json>
        }
        ComputedFields: never
        Insert: {
          ads_enabled?: boolean | null
          created_at?: string
          disabled_regions?: string[] | null
          key: string
          updated_at?: string
          value: NonNullable<Json>
        }
        Update: {
          ads_enabled?: boolean | null
          created_at?: string
          disabled_regions?: string[] | null
          key?: string
          updated_at?: string
          value?: NonNullable<Json>
        }
        Relationships: []
      }
      social_videos: {
        Row: {
          ai_topics: string[]
          comments_count: number
          created_at: string
          description: string | null
          id: string
          is_active: boolean
          is_featured: boolean
          likes_count: number
          made_for_kids: boolean | null
          moderation_disabled: boolean
          product_external_url: string | null
          product_id: string | null
          product_image: string | null
          product_price: number | null
          product_title: string | null
          saves_count: number
          search_embedding: string | null
          search_indexed_at: string | null
          shares_count: number
          thumbnail_url: string | null
          updated_at: string
          user_id: string
          video_url: string
          views_count: number
        }
        ComputedFields: never
        Insert: {
          ai_topics?: string[]
          comments_count?: number
          created_at?: string
          description?: string | null
          id?: string
          is_active?: boolean
          is_featured?: boolean
          likes_count?: number
          made_for_kids?: boolean | null
          moderation_disabled?: boolean
          product_external_url?: string | null
          product_id?: string | null
          product_image?: string | null
          product_price?: number | null
          product_title?: string | null
          saves_count?: number
          search_embedding?: string | null
          search_indexed_at?: string | null
          shares_count?: number
          thumbnail_url?: string | null
          updated_at?: string
          user_id: string
          video_url: string
          views_count?: number
        }
        Update: {
          ai_topics?: string[]
          comments_count?: number
          created_at?: string
          description?: string | null
          id?: string
          is_active?: boolean
          is_featured?: boolean
          likes_count?: number
          made_for_kids?: boolean | null
          moderation_disabled?: boolean
          product_external_url?: string | null
          product_id?: string | null
          product_image?: string | null
          product_price?: number | null
          product_title?: string | null
          saves_count?: number
          search_embedding?: string | null
          search_indexed_at?: string | null
          shares_count?: number
          thumbnail_url?: string | null
          updated_at?: string
          user_id?: string
          video_url?: string
          views_count?: number
        }
        Relationships: [
          {
            foreignKeyName: "social_videos_product_id_fkey"
            columns: ["product_id"]
            isOneToOne: false
            referencedRelation: "products"
            referencedColumns: ["id"]
          },
        ]
      }
      stores: {
        Row: {
          banner_url: string | null
          contact_email: string | null
          contact_phone: string | null
          created_at: string
          description: string | null
          id: string
          is_active: boolean
          is_verified: boolean
          logo_url: string | null
          name: string
          owner_id: string
          policy: string | null
          rating_avg: number
          rating_count: number
          slug: string
          updated_at: string
        }
        ComputedFields: never
        Insert: {
          banner_url?: string | null
          contact_email?: string | null
          contact_phone?: string | null
          created_at?: string
          description?: string | null
          id?: string
          is_active?: boolean
          is_verified?: boolean
          logo_url?: string | null
          name: string
          owner_id: string
          policy?: string | null
          rating_avg?: number
          rating_count?: number
          slug: string
          updated_at?: string
        }
        Update: {
          banner_url?: string | null
          contact_email?: string | null
          contact_phone?: string | null
          created_at?: string
          description?: string | null
          id?: string
          is_active?: boolean
          is_verified?: boolean
          logo_url?: string | null
          name?: string
          owner_id?: string
          policy?: string | null
          rating_avg?: number
          rating_count?: number
          slug?: string
          updated_at?: string
        }
        Relationships: []
      }
      subscription_plans: {
        Row: {
          benefits: NonNullable<Json>
          code: string
          created_at: string
          duration_days: number | null
          id: string
          is_active: boolean
          name: string
          price_brl: number
          slots: number
          sort_order: number
          tier: number
        }
        ComputedFields: never
        Insert: {
          benefits?: NonNullable<Json>
          code: string
          created_at?: string
          duration_days?: number | null
          id?: string
          is_active?: boolean
          name: string
          price_brl?: number
          slots?: number
          sort_order?: number
          tier: number
        }
        Update: {
          benefits?: NonNullable<Json>
          code?: string
          created_at?: string
          duration_days?: number | null
          id?: string
          is_active?: boolean
          name?: string
          price_brl?: number
          slots?: number
          sort_order?: number
          tier?: number
        }
        Relationships: []
      }
      subscription_transactions: {
        Row: {
          amount_brl: number
          auto_renewing: boolean
          cancelled_at: string | null
          created_at: string
          currency: string
          id: string
          last_validated_at: string | null
          period_end: string | null
          period_start: string | null
          plan_id: string
          provider: string
          purchase_token: string | null
          raw: NonNullable<Json>
          status: string
          transaction_id: string | null
          updated_at: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          amount_brl?: number
          auto_renewing?: boolean
          cancelled_at?: string | null
          created_at?: string
          currency?: string
          id?: string
          last_validated_at?: string | null
          period_end?: string | null
          period_start?: string | null
          plan_id: string
          provider?: string
          purchase_token?: string | null
          raw?: NonNullable<Json>
          status?: string
          transaction_id?: string | null
          updated_at?: string
          user_id: string
        }
        Update: {
          amount_brl?: number
          auto_renewing?: boolean
          cancelled_at?: string | null
          created_at?: string
          currency?: string
          id?: string
          last_validated_at?: string | null
          period_end?: string | null
          period_start?: string | null
          plan_id?: string
          provider?: string
          purchase_token?: string | null
          raw?: NonNullable<Json>
          status?: string
          transaction_id?: string | null
          updated_at?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "subscription_transactions_plan_id_fkey"
            columns: ["plan_id"]
            isOneToOne: false
            referencedRelation: "subscription_plans"
            referencedColumns: ["id"]
          },
        ]
      }
      user_app_preferences: {
        Row: {
          created_at: string
          updated_at: string
          user_id: string
          vip_affiliate_help_enabled: boolean
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          updated_at?: string
          user_id: string
          vip_affiliate_help_enabled?: boolean
        }
        Update: {
          created_at?: string
          updated_at?: string
          user_id?: string
          vip_affiliate_help_enabled?: boolean
        }
        Relationships: []
      }
      user_follows: {
        Row: {
          created_at: string
          follower_id: string
          following_id: string
          id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          follower_id: string
          following_id: string
          id?: string
        }
        Update: {
          created_at?: string
          follower_id?: string
          following_id?: string
          id?: string
        }
        Relationships: []
      }
      user_points: {
        Row: {
          balance: number
          updated_at: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          balance?: number
          updated_at?: string
          user_id: string
        }
        Update: {
          balance?: number
          updated_at?: string
          user_id?: string
        }
        Relationships: []
      }
      user_push_tokens: {
        Row: {
          created_at: string
          id: string
          platform: string
          token: string
          updated_at: string
          user_agent: string | null
          user_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          id?: string
          platform?: string
          token: string
          updated_at?: string
          user_agent?: string | null
          user_id: string
        }
        Update: {
          created_at?: string
          id?: string
          platform?: string
          token?: string
          updated_at?: string
          user_agent?: string | null
          user_id?: string
        }
        Relationships: []
      }
      user_reports: {
        Row: {
          conversation_id: string | null
          created_at: string
          id: string
          reason: string
          reported_user_id: string
          reporter_id: string
          status: string
        }
        ComputedFields: never
        Insert: {
          conversation_id?: string | null
          created_at?: string
          id?: string
          reason: string
          reported_user_id: string
          reporter_id: string
          status?: string
        }
        Update: {
          conversation_id?: string | null
          created_at?: string
          id?: string
          reason?: string
          reported_user_id?: string
          reporter_id?: string
          status?: string
        }
        Relationships: [
          {
            foreignKeyName: "user_reports_conversation_id_fkey"
            columns: ["conversation_id"]
            isOneToOne: false
            referencedRelation: "conversations"
            referencedColumns: ["id"]
          },
        ]
      }
      user_roles: {
        Row: {
          created_at: string
          id: string
          role: Database["public"]["Enums"]["app_role"]
          user_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          id?: string
          role: Database["public"]["Enums"]["app_role"]
          user_id: string
        }
        Update: {
          created_at?: string
          id?: string
          role?: Database["public"]["Enums"]["app_role"]
          user_id?: string
        }
        Relationships: []
      }
      user_subscriptions: {
        Row: {
          activated_at: string
          activated_by: string | null
          created_at: string
          expires_at: string | null
          extra_slots: number
          id: string
          plan_id: string
          slots_total: number
          slots_used: number
          status: string
          tier: number
          updated_at: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          activated_at?: string
          activated_by?: string | null
          created_at?: string
          expires_at?: string | null
          extra_slots?: number
          id?: string
          plan_id: string
          slots_total?: number
          slots_used?: number
          status?: string
          tier?: number
          updated_at?: string
          user_id: string
        }
        Update: {
          activated_at?: string
          activated_by?: string | null
          created_at?: string
          expires_at?: string | null
          extra_slots?: number
          id?: string
          plan_id?: string
          slots_total?: number
          slots_used?: number
          status?: string
          tier?: number
          updated_at?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "user_subscriptions_plan_id_fkey"
            columns: ["plan_id"]
            isOneToOne: false
            referencedRelation: "subscription_plans"
            referencedColumns: ["id"]
          },
        ]
      }
      user_video_feedback: {
        Row: {
          not_interested: boolean
          updated_at: string
          user_id: string
          video_id: string
        }
        ComputedFields: never
        Insert: {
          not_interested?: boolean
          updated_at?: string
          user_id: string
          video_id: string
        }
        Update: {
          not_interested?: boolean
          updated_at?: string
          user_id?: string
          video_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "user_video_feedback_video_id_fkey"
            columns: ["video_id"]
            isOneToOne: false
            referencedRelation: "social_videos"
            referencedColumns: ["id"]
          },
        ]
      }
      video_comment_creator_hearts: {
        Row: {
          comment_id: string
          created_at: string
        }
        ComputedFields: never
        Insert: {
          comment_id: string
          created_at?: string
        }
        Update: {
          comment_id?: string
          created_at?: string
        }
        Relationships: [
          {
            foreignKeyName: "video_comment_creator_hearts_comment_id_fkey"
            columns: ["comment_id"]
            isOneToOne: true
            referencedRelation: "video_comments"
            referencedColumns: ["id"]
          },
        ]
      }
      video_comment_dislikes: {
        Row: {
          comment_id: string
          created_at: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          comment_id: string
          created_at?: string
          user_id: string
        }
        Update: {
          comment_id?: string
          created_at?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "video_comment_dislikes_comment_id_fkey"
            columns: ["comment_id"]
            isOneToOne: false
            referencedRelation: "video_comments"
            referencedColumns: ["id"]
          },
          {
            foreignKeyName: "video_comment_dislikes_user_id_fkey"
            columns: ["user_id"]
            isOneToOne: false
            referencedRelation: "profiles"
            referencedColumns: ["id"]
          },
        ]
      }
      video_comment_likes: {
        Row: {
          comment_id: string
          created_at: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          comment_id: string
          created_at?: string
          user_id: string
        }
        Update: {
          comment_id?: string
          created_at?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "video_comment_likes_comment_id_fkey"
            columns: ["comment_id"]
            isOneToOne: false
            referencedRelation: "video_comments"
            referencedColumns: ["id"]
          },
          {
            foreignKeyName: "video_comment_likes_user_id_fkey"
            columns: ["user_id"]
            isOneToOne: false
            referencedRelation: "profiles"
            referencedColumns: ["id"]
          },
        ]
      }
      video_comment_pins: {
        Row: {
          comment_id: string
          created_at: string
          video_id: string
        }
        ComputedFields: never
        Insert: {
          comment_id: string
          created_at?: string
          video_id: string
        }
        Update: {
          comment_id?: string
          created_at?: string
          video_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "video_comment_pins_comment_id_fkey"
            columns: ["comment_id"]
            isOneToOne: true
            referencedRelation: "video_comments"
            referencedColumns: ["id"]
          },
          {
            foreignKeyName: "video_comment_pins_video_id_fkey"
            columns: ["video_id"]
            isOneToOne: true
            referencedRelation: "social_videos"
            referencedColumns: ["id"]
          },
        ]
      }
      video_comments: {
        Row: {
          ai_hidden: boolean
          content: string
          created_at: string
          edited_at: string | null
          id: string
          likes_count: number
          parent_id: string | null
          user_id: string
          video_id: string
        }
        ComputedFields: never
        Insert: {
          ai_hidden?: boolean
          content: string
          created_at?: string
          edited_at?: string | null
          id?: string
          likes_count?: number
          parent_id?: string | null
          user_id: string
          video_id: string
        }
        Update: {
          ai_hidden?: boolean
          content?: string
          created_at?: string
          edited_at?: string | null
          id?: string
          likes_count?: number
          parent_id?: string | null
          user_id?: string
          video_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "video_comments_parent_id_fkey"
            columns: ["parent_id"]
            isOneToOne: false
            referencedRelation: "video_comments"
            referencedColumns: ["id"]
          },
          {
            foreignKeyName: "video_comments_video_id_fkey"
            columns: ["video_id"]
            isOneToOne: false
            referencedRelation: "social_videos"
            referencedColumns: ["id"]
          },
        ]
      }
      video_copy_scan_jobs: {
        Row: {
          attempts: number
          byte_length: number | null
          checked_at: string | null
          created_at: string
          id: string
          lease_until: string | null
          next_attempt_at: string
          object_key: string
          object_version: string
          sha256: string | null
          status: string
          video_id: string
        }
        ComputedFields: never
        Insert: {
          attempts?: number
          byte_length?: number | null
          checked_at?: string | null
          created_at?: string
          id?: string
          lease_until?: string | null
          next_attempt_at?: string
          object_key: string
          object_version: string
          sha256?: string | null
          status?: string
          video_id: string
        }
        Update: {
          attempts?: number
          byte_length?: number | null
          checked_at?: string | null
          created_at?: string
          id?: string
          lease_until?: string | null
          next_attempt_at?: string
          object_key?: string
          object_version?: string
          sha256?: string | null
          status?: string
          video_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "video_copy_scan_jobs_video_id_fkey"
            columns: ["video_id"]
            isOneToOne: false
            referencedRelation: "social_videos"
            referencedColumns: ["id"]
          },
        ]
      }
      video_engagement_sessions: {
        Row: {
          affinity_applied: boolean
          completed: boolean
          completion_rate: number
          created_at: string
          effective_watch_time_ms: number
          id: string
          impression_id: string
          quick_skip: boolean
          replay_count: number
          updated_at: string
          user_id: string | null
          video_duration_ms: number
          video_id: string
          watch_time_ms: number
          watched_10s: boolean
          watched_2s: boolean
          watched_5s: boolean
        }
        ComputedFields: never
        Insert: {
          affinity_applied?: boolean
          completed?: boolean
          completion_rate?: number
          created_at?: string
          effective_watch_time_ms?: number
          id?: string
          impression_id: string
          quick_skip?: boolean
          replay_count?: number
          updated_at?: string
          user_id?: string | null
          video_duration_ms?: number
          video_id: string
          watch_time_ms?: number
          watched_10s?: boolean
          watched_2s?: boolean
          watched_5s?: boolean
        }
        Update: {
          affinity_applied?: boolean
          completed?: boolean
          completion_rate?: number
          created_at?: string
          effective_watch_time_ms?: number
          id?: string
          impression_id?: string
          quick_skip?: boolean
          replay_count?: number
          updated_at?: string
          user_id?: string | null
          video_duration_ms?: number
          video_id?: string
          watch_time_ms?: number
          watched_10s?: boolean
          watched_2s?: boolean
          watched_5s?: boolean
        }
        Relationships: [
          {
            foreignKeyName: "video_engagement_sessions_video_id_fkey"
            columns: ["video_id"]
            isOneToOne: false
            referencedRelation: "social_videos"
            referencedColumns: ["id"]
          },
        ]
      }
      video_likes: {
        Row: {
          created_at: string
          user_id: string
          video_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          user_id: string
          video_id: string
        }
        Update: {
          created_at?: string
          user_id?: string
          video_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "video_likes_video_id_fkey"
            columns: ["video_id"]
            isOneToOne: false
            referencedRelation: "social_videos"
            referencedColumns: ["id"]
          },
        ]
      }
      video_metric_goals: {
        Row: {
          created_at: string
          duration_minutes: number
          is_active: boolean
          owner_id: string
          start_likes: number
          start_shares: number
          start_views: number
          started_at: string
          target_likes: number
          target_shares: number
          target_views: number
          updated_at: string
          video_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          duration_minutes?: number
          is_active?: boolean
          owner_id: string
          start_likes?: number
          start_shares?: number
          start_views?: number
          started_at?: string
          target_likes?: number
          target_shares?: number
          target_views?: number
          updated_at?: string
          video_id: string
        }
        Update: {
          created_at?: string
          duration_minutes?: number
          is_active?: boolean
          owner_id?: string
          start_likes?: number
          start_shares?: number
          start_views?: number
          started_at?: string
          target_likes?: number
          target_shares?: number
          target_views?: number
          updated_at?: string
          video_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "video_metric_goals_video_id_fkey"
            columns: ["video_id"]
            isOneToOne: true
            referencedRelation: "social_videos"
            referencedColumns: ["id"]
          },
        ]
      }
      video_moderation_logs: {
        Row: {
          admin_id: string
          admin_name: string | null
          created_at: string
          id: string
          ip_address: string | null
          owner_id: string
          reason: string
          video_id: string
        }
        ComputedFields: never
        Insert: {
          admin_id: string
          admin_name?: string | null
          created_at?: string
          id?: string
          ip_address?: string | null
          owner_id: string
          reason: string
          video_id: string
        }
        Update: {
          admin_id?: string
          admin_name?: string | null
          created_at?: string
          id?: string
          ip_address?: string | null
          owner_id?: string
          reason?: string
          video_id?: string
        }
        Relationships: []
      }
      video_point_promotion_campaigns: {
        Row: {
          cost_points: number
          created_at: string
          duration_days: number
          ends_at: string
          id: string
          impressions: number
          objective: string
          product_clicks: number
          profile_visits: number
          qualified_views: number
          request_id: string
          starts_at: string
          status: string
          user_id: string
          video_id: string
        }
        ComputedFields: never
        Insert: {
          cost_points: number
          created_at?: string
          duration_days: number
          ends_at: string
          id?: string
          impressions?: number
          objective: string
          product_clicks?: number
          profile_visits?: number
          qualified_views?: number
          request_id: string
          starts_at?: string
          status?: string
          user_id: string
          video_id: string
        }
        Update: {
          cost_points?: number
          created_at?: string
          duration_days?: number
          ends_at?: string
          id?: string
          impressions?: number
          objective?: string
          product_clicks?: number
          profile_visits?: number
          qualified_views?: number
          request_id?: string
          starts_at?: string
          status?: string
          user_id?: string
          video_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "video_point_promotion_campaigns_video_id_fkey"
            columns: ["video_id"]
            isOneToOne: false
            referencedRelation: "social_videos"
            referencedColumns: ["id"]
          },
        ]
      }
      video_reposts: {
        Row: {
          created_at: string
          user_id: string
          video_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          user_id: string
          video_id: string
        }
        Update: {
          created_at?: string
          user_id?: string
          video_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "video_reposts_video_id_fkey"
            columns: ["video_id"]
            isOneToOne: false
            referencedRelation: "social_videos"
            referencedColumns: ["id"]
          },
        ]
      }
      video_safety_labels: {
        Row: {
          asset_sha256: string | null
          labels: string[]
          source_url: string
          updated_at: string
          video_id: string
        }
        ComputedFields: never
        Insert: {
          asset_sha256?: string | null
          labels?: string[]
          source_url: string
          updated_at?: string
          video_id: string
        }
        Update: {
          asset_sha256?: string | null
          labels?: string[]
          source_url?: string
          updated_at?: string
          video_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "video_safety_labels_video_id_fkey"
            columns: ["video_id"]
            isOneToOne: true
            referencedRelation: "social_videos"
            referencedColumns: ["id"]
          },
        ]
      }
      video_saves: {
        Row: {
          created_at: string
          user_id: string
          video_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          user_id: string
          video_id: string
        }
        Update: {
          created_at?: string
          user_id?: string
          video_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "video_saves_video_id_fkey"
            columns: ["video_id"]
            isOneToOne: false
            referencedRelation: "social_videos"
            referencedColumns: ["id"]
          },
        ]
      }
      video_shares: {
        Row: {
          channel: string
          created_at: string
          id: string
          user_id: string | null
          video_id: string
        }
        ComputedFields: never
        Insert: {
          channel?: string
          created_at?: string
          id?: string
          user_id?: string | null
          video_id: string
        }
        Update: {
          channel?: string
          created_at?: string
          id?: string
          user_id?: string | null
          video_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "video_shares_video_id_fkey"
            columns: ["video_id"]
            isOneToOne: false
            referencedRelation: "social_videos"
            referencedColumns: ["id"]
          },
        ]
      }
      video_view_events: {
        Row: {
          completed: boolean
          created_at: string
          duration_seconds: number | null
          id: string
          impression_id: string | null
          progress_pct: number
          qualified_at: string | null
          source: string
          user_id: string | null
          video_id: string
          viewer_key: string | null
          watch_time_ms: number | null
        }
        ComputedFields: never
        Insert: {
          completed?: boolean
          created_at?: string
          duration_seconds?: number | null
          id?: string
          impression_id?: string | null
          progress_pct?: number
          qualified_at?: string | null
          source?: string
          user_id?: string | null
          video_id: string
          viewer_key?: string | null
          watch_time_ms?: number | null
        }
        Update: {
          completed?: boolean
          created_at?: string
          duration_seconds?: number | null
          id?: string
          impression_id?: string | null
          progress_pct?: number
          qualified_at?: string | null
          source?: string
          user_id?: string | null
          video_id?: string
          viewer_key?: string | null
          watch_time_ms?: number | null
        }
        Relationships: [
          {
            foreignKeyName: "video_view_events_video_id_fkey"
            columns: ["video_id"]
            isOneToOne: false
            referencedRelation: "social_videos"
            referencedColumns: ["id"]
          },
        ]
      }
      video_viral_scores: {
        Row: {
          computed_at: string
          sample_size: number
          score: number
          stage: number
          video_id: string
          viewers_15m: number
          viewers_1h: number
          viewers_6h: number
        }
        ComputedFields: never
        Insert: {
          computed_at?: string
          sample_size: number
          score: number
          stage: number
          video_id: string
          viewers_15m?: number
          viewers_1h?: number
          viewers_6h?: number
        }
        Update: {
          computed_at?: string
          sample_size?: number
          score?: number
          stage?: number
          video_id?: string
          viewers_15m?: number
          viewers_1h?: number
          viewers_6h?: number
        }
        Relationships: [
          {
            foreignKeyName: "video_viral_scores_video_id_fkey"
            columns: ["video_id"]
            isOneToOne: true
            referencedRelation: "social_videos"
            referencedColumns: ["id"]
          },
        ]
      }
      vip_affiliate_links: {
        Row: {
          created_at: string
          id: string
          label: string | null
          slot_index: number
          updated_at: string
          url: string | null
          user_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          id?: string
          label?: string | null
          slot_index: number
          updated_at?: string
          url?: string | null
          user_id: string
        }
        Update: {
          created_at?: string
          id?: string
          label?: string | null
          slot_index?: number
          updated_at?: string
          url?: string | null
          user_id?: string
        }
        Relationships: []
      }
      vip_ai_search_events: {
        Row: {
          api_candidates: number
          created_at: string
          duration_ms: number | null
          error_code: string | null
          error_summary: string | null
          filters: NonNullable<Json>
          final_results: number
          hard_filtered: number
          intent: Json | null
          original_query: string
          product_head: string | null
          ranked_candidates: number
          rejection_stats: NonNullable<Json>
          request_id: string
          strategy: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          api_candidates?: number
          created_at?: string
          duration_ms?: number | null
          error_code?: string | null
          error_summary?: string | null
          filters?: NonNullable<Json>
          final_results?: number
          hard_filtered?: number
          intent?: Json | null
          original_query: string
          product_head?: string | null
          ranked_candidates?: number
          rejection_stats?: NonNullable<Json>
          request_id: string
          strategy?: string
          user_id: string
        }
        Update: {
          api_candidates?: number
          created_at?: string
          duration_ms?: number | null
          error_code?: string | null
          error_summary?: string | null
          filters?: NonNullable<Json>
          final_results?: number
          hard_filtered?: number
          intent?: Json | null
          original_query?: string
          product_head?: string | null
          ranked_candidates?: number
          rejection_stats?: NonNullable<Json>
          request_id?: string
          strategy?: string
          user_id?: string
        }
        Relationships: []
      }
      vip_ai_search_history: {
        Row: {
          id: string
          ml_product_id: string
          shown_at: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          id?: string
          ml_product_id: string
          shown_at?: string
          user_id: string
        }
        Update: {
          id?: string
          ml_product_id?: string
          shown_at?: string
          user_id?: string
        }
        Relationships: []
      }
      vip_ai_search_usage: {
        Row: {
          count: number
          day: string
          updated_at: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          count?: number
          day?: string
          updated_at?: string
          user_id: string
        }
        Update: {
          count?: number
          day?: string
          updated_at?: string
          user_id?: string
        }
        Relationships: []
      }
      vip_extra_search_credits: {
        Row: {
          balance: number
          created_at: string
          total_purchased: number
          updated_at: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          balance?: number
          created_at?: string
          total_purchased?: number
          updated_at?: string
          user_id: string
        }
        Update: {
          balance?: number
          created_at?: string
          total_purchased?: number
          updated_at?: string
          user_id?: string
        }
        Relationships: []
      }
      vip_extra_search_purchases: {
        Row: {
          created_at: string
          id: string
          notes: string | null
          provider: string
          quantity: number
          resolved_at: string | null
          resolved_by: string | null
          status: string
          total_brl: number
          unit_price_brl: number
          updated_at: string
          user_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          id?: string
          notes?: string | null
          provider?: string
          quantity: number
          resolved_at?: string | null
          resolved_by?: string | null
          status?: string
          total_brl: number
          unit_price_brl: number
          updated_at?: string
          user_id: string
        }
        Update: {
          created_at?: string
          id?: string
          notes?: string | null
          provider?: string
          quantity?: number
          resolved_at?: string | null
          resolved_by?: string | null
          status?: string
          total_brl?: number
          unit_price_brl?: number
          updated_at?: string
          user_id?: string
        }
        Relationships: []
      }
      vip_ml_proxy_requests: {
        Row: {
          created_at: string
          request_id: number
          user_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          request_id: number
          user_id: string
        }
        Update: {
          created_at?: string
          request_id?: number
          user_id?: string
        }
        Relationships: []
      }
      vip_pending_publications: {
        Row: {
          created_at: string
          id: string
          ml_product_id: string
          permalink: string | null
          price: number | null
          product_snapshot: Json | null
          thumbnail: string | null
          title: string | null
          user_id: string
        }
        ComputedFields: never
        Insert: {
          created_at?: string
          id?: string
          ml_product_id: string
          permalink?: string | null
          price?: number | null
          product_snapshot?: Json | null
          thumbnail?: string | null
          title?: string | null
          user_id: string
        }
        Update: {
          created_at?: string
          id?: string
          ml_product_id?: string
          permalink?: string | null
          price?: number | null
          product_snapshot?: Json | null
          thumbnail?: string | null
          title?: string | null
          user_id?: string
        }
        Relationships: []
      }
    }
    Views: {
      [_ in never]: never
    }
    Functions: {
      accept_conversation: { Args: { conv_id: string }; Returns: undefined }
      account_is_active: { Args: { _id: string }; Returns: boolean }
      activate_subscription_plan: {
        Args: { _plan_id: string; _user_id: string }
        Returns: {
          activated_at: string
          activated_by: string | null
          created_at: string
          expires_at: string | null
          extra_slots: number
          id: string
          plan_id: string
          slots_total: number
          slots_used: number
          status: string
          tier: number
          updated_at: string
          user_id: string
        }
        SetofOptions: {
          from: "*"
          to: "user_subscriptions"
          isOneToOne: true
          isSetofReturn: false
        }
      }
      active_notifications_get: {
        Args: Record<PropertyKey, never>
        Returns: {
          actor_id: string | null
          body: string | null
          count: number
          created_at: string
          expires_at: string | null
          group_key: string | null
          id: string
          is_active: boolean
          is_system_protected: boolean | null
          link: string | null
          product_id: string | null
          read_at: string | null
          title: string
          type: Database["public"]["Enums"]["notification_type"]
          user_id: string | null
        }[]
        SetofOptions: {
          from: "*"
          to: "notifications"
          isOneToOne: false
          isSetofReturn: true
        }
      }
      admin_approve_extra_search_request: {
        Args: { _request_id: string }
        Returns: {
          created_at: string
          id: string
          notes: string | null
          provider: string
          quantity: number
          resolved_at: string | null
          resolved_by: string | null
          status: string
          total_brl: number
          unit_price_brl: number
          updated_at: string
          user_id: string
        }
        SetofOptions: {
          from: "*"
          to: "vip_extra_search_purchases"
          isOneToOne: true
          isSetofReturn: false
        }
      }
      admin_approve_seller_application: {
        Args: {
          _application_id: string
          _store_name: string
          _store_slug: string
        }
        Returns: string
      }
      admin_ban_user: {
        Args: { ban: boolean; target_user_id: string }
        Returns: undefined
      }
      admin_deactivate_video: { Args: { _video_id: string }; Returns: boolean }
      admin_delete_user: {
        Args: { target_user_id: string }
        Returns: undefined
      }
      admin_delete_video: {
        Args: { _ip?: string; _reason?: string; _video_id: string }
        Returns: undefined
      }
      admin_get_video_review_draft: {
        Args: { _source_url: string; _video_id: string }
        Returns: Json
      }
      admin_hold_video_review: {
        Args: {
          _labels: string[]
          _note: string
          _source_url: string
          _video_id: string
        }
        Returns: string
      }
      admin_moderate_user: {
        Args: { _action: string; _reason?: string; _user_id: string }
        Returns: boolean
      }
      admin_reject_extra_search_request: {
        Args: { _notes?: string; _request_id: string }
        Returns: {
          created_at: string
          id: string
          notes: string | null
          provider: string
          quantity: number
          resolved_at: string | null
          resolved_by: string | null
          status: string
          total_brl: number
          unit_price_brl: number
          updated_at: string
          user_id: string
        }
        SetofOptions: {
          from: "*"
          to: "vip_extra_search_purchases"
          isOneToOne: true
          isSetofReturn: false
        }
      }
      admin_review_social_text: {
        Args: { _decision: string; _event_id: string; _note: string }
        Returns: boolean
      }
      admin_save_video_review_draft: {
        Args: {
          _labels: string[]
          _note: string
          _source_url: string
          _video_id: string
        }
        Returns: string
      }
      admin_save_video_viewer_review: {
        Args: {
          _labels: string[]
          _note: string
          _source_url: string
          _video_id: string
        }
        Returns: string
      }
      admin_set_video_metrics: {
        Args: {
          _likes: number
          _shares: number
          _video_id: string
          _views: number
        }
        Returns: undefined
      }
      admin_set_video_metrics_full: {
        Args: {
          _comments: number
          _likes: number
          _saves: number
          _shares: number
          _video_id: string
          _views: number
        }
        Returns: undefined
      }
      admin_social_text_violations: { Args: { _limit?: number }; Returns: Json }
      admin_user_history: {
        Args: { _user_id: string }
        Returns: {
          created_at: string
          detail: string
          id: string
          kind: string
        }[]
      }
      admin_video_ai_candidates: {
        Args: Record<PropertyKey, never>
        Returns: {
          analisado_em: string
          parecer: Json
          status: string
          video_id: string
        }[]
      }
      adult_features_allowed: { Args: { _user_id: string }; Returns: boolean }
      af_video_lexical_vector: {
        Args: { _description: string; _product: string; _topics: string[] }
        Returns: unknown
      }
      af_viral_candidate_allowed: {
        Args: { _video_id: string }
        Returns: boolean
      }
      age_band_from_birth_date: {
        Args: { _birth_date: string }
        Returns: string
      }
      age_moderation_queue: { Args: Record<PropertyKey, never>; Returns: Json }
      app_activity: { Args: Record<PropertyKey, never>; Returns: boolean }
      appeal_age_decision: { Args: { _explanation: string }; Returns: string }
      apply_didit_age_assurance: {
        Args: {
          _didit_status: string
          _session_id?: string
          _user_id: string
          _verified_birth_date?: string
        }
        Returns: string
      }
      apply_play_age_assurance: {
        Args: {
          _age_lower?: number
          _age_range_source?: string
          _age_upper?: number
          _install_id_hash?: string
          _play_status: string
          _user_id: string
        }
        Returns: string
      }
      begin_qualified_video_view: {
        Args: {
          _impression_id: string
          _source?: string
          _video_id: string
          _viewer_token?: string
        }
        Returns: Json
      }
      bind_progressive_age_session: {
        Args: { _attempt: string; _session: string }
        Returns: undefined
      }
      block_user: { Args: { target_user_id: string }; Returns: undefined }
      boost_product: {
        Args: { _kind?: string; _product_id: string }
        Returns: string
      }
      can_view_chat_story: { Args: { _owner: string }; Returns: boolean }
      cancel_progressive_age_attempt: {
        Args: { _review: string }
        Returns: undefined
      }
      chat_typing_allowed: {
        Args: { _conversation_id: string }
        Returns: boolean
      }
      claim_didit_webhook_event: {
        Args: {
          _decision_sha256?: string
          _environment: string
          _event_id: string
          _payload_sha256: string
          _session_id: string
          _status: string
          _user_id: string
          _webhook_type: string
        }
        Returns: string
      }
      claim_profile_cover_audio: {
        Args: { _profile_id: string }
        Returns: boolean
      }
      claim_secondary_ai_review_job: {
        Args: Record<PropertyKey, never>
        Returns: {
          asset_sha256: string
          attempts: number
          candidate: Json | null
          created_at: string
          evidence_revision: string
          frame_count: number
          id: string
          inference_started: boolean
          lease_id: string | null
          lease_until: string | null
          next_attempt_at: string
          policy_version: string
          priority: number
          status: string
          updated_at: string
          video_id: string
        }[]
        SetofOptions: {
          from: "*"
          to: "secondary_ai_review_jobs"
          isOneToOne: false
          isSetofReturn: true
        }
      }
      confirm_qualified_video_view: {
        Args: {
          _view_token: string
          _viewer_token?: string
          _watch_time_ms: number
        }
        Returns: Json
      }
      consume_feature: {
        Args: { _feature_key: string; _ref_id?: string }
        Returns: {
          allowed: boolean
          limit_value: number
          period_start: string
          used: number
        }[]
      }
      consume_gift_deploy_rate_limit: {
        Args: { _limit: number; _window_start: string }
        Returns: number
      }
      consume_vip_ai_search: {
        Args: { _day: string; _limit: number; _user_id: string }
        Returns: {
          allowed: boolean
          used: number
        }[]
      }
      create_extra_search_request: {
        Args: { _provider?: string; _quantity: number }
        Returns: {
          created_at: string
          id: string
          notes: string | null
          provider: string
          quantity: number
          resolved_at: string | null
          resolved_by: string | null
          status: string
          total_brl: number
          unit_price_brl: number
          updated_at: string
          user_id: string
        }
        SetofOptions: {
          from: "*"
          to: "vip_extra_search_purchases"
          isOneToOne: true
          isSetofReturn: false
        }
      }
      delete_own_message: { Args: { _message_id: string }; Returns: boolean }
      delete_user_account: {
        Args: Record<PropertyKey, never>
        Returns: undefined
      }
      dismiss_age_review: {
        Args: { _reason: string; _review: string }
        Returns: undefined
      }
      edit_social_text: {
        Args: { _content: string; _id: string; _kind: string }
        Returns: boolean
      }
      effective_tier: { Args: { _user_id: string }; Returns: number }
      expire_subscriptions: {
        Args: Record<PropertyKey, never>
        Returns: number
      }
      expired_chat_story_paths: {
        Args: { _limit?: number }
        Returns: {
          id: string
          media_path: string
        }[]
      }
      finish_secondary_ai_review_job: {
        Args: {
          p_candidate?: Json
          p_id: string
          p_lease: string
          p_outcome: string
        }
        Returns: boolean
      }
      get_creator_vip_analytics: { Args: { _since?: string }; Returns: Json }
      get_monthly_ranking: {
        Args: { _limit?: number; _mes: string }
        Returns: {
          avatar_url: string
          display_name: string
          tier: number
          total_cliques: number
          user_id: string
        }[]
      }
      get_my_extra_search_credits: {
        Args: Record<PropertyKey, never>
        Returns: number
      }
      get_my_private_profile: {
        Args: Record<PropertyKey, never>
        Returns: {
          cep: string
          phone: string
        }[]
      }
      get_product_ranking_for_user: {
        Args: { _product_id: string; _user_id: string }
        Returns: {
          melhor_plano_acima: number
          plano_atual: number
          planos_acima_count: number
          posicao: number
          total_vendedores: number
        }[]
      }
      get_store_contact: {
        Args: { _store_id: string }
        Returns: {
          contact_email: string
          contact_phone: string
        }[]
      }
      get_video_comment_extras: {
        Args: { _ids: string[]; _video_id: string }
        Returns: {
          creator_hearted: boolean
          disliked: boolean
          id: string
          pinned: boolean
        }[]
      }
      has_any_role: {
        Args: {
          _roles: Database["public"]["Enums"]["app_role"][]
          _user_id: string
        }
        Returns: boolean
      }
      has_feature: {
        Args: { _feature_key: string; _user_id: string }
        Returns: boolean
      }
      has_min_followers: {
        Args: { _min: number; _user_id: string }
        Returns: boolean
      }
      has_role: {
        Args: {
          _role: Database["public"]["Enums"]["app_role"]
          _user_id: string
        }
        Returns: boolean
      }
      import_legacy_verified_age: {
        Args: { _birth_date: string; _session: string }
        Returns: undefined
      }
      increment_live_likes: {
        Args: { _delta: number; _live_id: string }
        Returns: number
      }
      is_admin:
        | { Args: Record<PropertyKey, never>; Returns: boolean }
        | { Args: { user_id: string }; Returns: boolean }
      is_blocked_between: { Args: { _a: string; _b: string }; Returns: boolean }
      is_editor: { Args: { user_id: string }; Returns: boolean }
      is_vip_user: { Args: { _user_id: string }; Returns: boolean }
      legacy_age_sessions_pending: { Args: { _limit?: number }; Returns: Json }
      mark_conversation_read: { Args: { conv_id: string }; Returns: undefined }
      moderate_age_report: {
        Args: { _confirmed: boolean; _report: string }
        Returns: number
      }
      moderated_edit_social_text: {
        Args: {
          _content: string
          _id: string
          _kind: string
          _request_id: string
        }
        Returns: Json
      }
      native_profile_history_set: { Args: { _enabled: boolean }; Returns: Json }
      native_profile_like_set: {
        Args: { _liked: boolean; _profile_user_id: string }
        Returns: Json
      }
      native_profile_social_get: {
        Args: { _profile_user_id: string }
        Returns: Json
      }
      native_profile_visit_record: {
        Args: { _profile_user_id: string }
        Returns: boolean
      }
      native_profile_visitors_get: {
        Args: { _before?: string; _before_user_id?: string; _limit?: number }
        Returns: {
          avatar_url: string
          display_name: string
          last_visited_at: string
          user_id: string
        }[]
      }
      notification_route_is_valid: {
        Args: { _link: string; _viewer: string }
        Returns: boolean
      }
      personalized_video_feed: {
        Args: { _limit?: number; _offset?: number }
        Returns: {
          score: number
          video_id: string
        }[]
      }
      play_age_band: {
        Args: { _age_lower: number; _age_upper: number }
        Returns: string
      }
      profile_cover_audio_allowed: {
        Args: { _user_id: string }
        Returns: boolean
      }
      profile_cover_video_config: { Args: { _user_id: string }; Returns: Json }
      profile_frame_select: {
        Args: { _frame_id: string }
        Returns: {
          benefits_active: boolean
          level: number
          next_level_xp: number
          selected_frame_id: string
          user_id: string
          xp: number
        }[]
      }
      profile_frames_get: {
        Args: { _user_ids: string[] }
        Returns: {
          benefits_active: boolean
          level: number
          next_level_xp: number
          selected_frame_id: string
          user_id: string
          xp: number
        }[]
      }
      progressive_age_read_allowed: {
        Args: Record<PropertyKey, never>
        Returns: boolean
      }
      progressive_age_snapshot: {
        Args: Record<PropertyKey, never>
        Returns: Json
      }
      progressive_declare_birth_date: {
        Args: { _birth_date: string }
        Returns: Json
      }
      prune_vip_ai_search_history: {
        Args: { _max_rows?: number; _retention_days?: number; _user_id: string }
        Returns: undefined
      }
      record_age_signal: {
        Args: {
          _active?: boolean
          _rule: string
          _source: string
          _user: string
        }
        Returns: number
      }
      record_video_engagement: {
        Args: {
          _completed?: boolean
          _impression_id: string
          _quick_skip?: boolean
          _replay_count?: number
          _video_duration_ms: number
          _video_id: string
          _watch_time_ms: number
        }
        Returns: boolean
      }
      refresh_profile_follow_counts: {
        Args: { target_id: string }
        Returns: undefined
      }
      refresh_smart_notifications: {
        Args: Record<PropertyKey, never>
        Returns: boolean
      }
      refresh_video_viral_scores: {
        Args: Record<PropertyKey, never>
        Returns: number
      }
      register_verified_age_identity: {
        Args: { _identity_hmac: string; _session: string; _user: string }
        Returns: undefined
      }
      report_underage_account: {
        Args: { _explanation: string; _target: string }
        Returns: string
      }
      reserve_ml_product_slot: { Args: { _user_id: string }; Returns: number }
      reserve_progressive_age_attempt: {
        Args: { _user: string }
        Returns: Json
      }
      reserve_secondary_ai_frame: {
        Args: { p_request_key: string }
        Returns: boolean
      }
      reserve_secondary_ai_job_frame: {
        Args: { p_id: string; p_index: number; p_lease: string }
        Returns: string
      }
      resolve_age_appeal: {
        Args: { _allow_verification: boolean; _appeal: string; _reason: string }
        Returns: undefined
      }
      search_social_videos: {
        Args: { match_count?: number; query_embedding: string }
        Returns: {
          similarity: number
          video_id: string
        }[]
      }
      search_video_topic_prefix: {
        Args: { _limit?: number; _query: string }
        Returns: {
          video_id: string
        }[]
      }
      secondary_ai_adult_authorized: {
        Args: { p_user_id: string }
        Returns: boolean
      }
      secondary_ai_confirmed_notice: {
        Args: { p_code: string; p_job_id: string }
        Returns: string
      }
      secondary_ai_publish_confirmed_label: {
        Args: {
          p_code: string
          p_job_id: string
          p_source_url: string
          p_verified_sha256: string
        }
        Returns: string
      }
      secondary_ai_restricted_playback_key: {
        Args: { p_user_id: string; p_video_id: string }
        Returns: string
      }
      send_live_gift_guarded: {
        Args: {
          _expected_price?: number
          _gift_id: string
          _live_id: string
          _quantity: number
          _request_id?: string
          _user_id: string
        }
        Returns: Json
      }
      set_chat_typing: {
        Args: { _conversation_id: string; _typing: boolean }
        Returns: boolean
      }
      set_declared_birth_date: {
        Args: { _birth_date: string }
        Returns: string
      }
      set_social_follow: {
        Args: { _following: boolean; _target_user_id: string }
        Returns: boolean
      }
      set_social_like: {
        Args: { _id: string; _kind: string; _liked: boolean }
        Returns: {
          id: string
          liked: boolean
          likes_count: number
        }[]
      }
      set_video_comment_creator_heart: {
        Args: { _comment_id: string; _hearted: boolean }
        Returns: boolean
      }
      set_video_comment_pin: {
        Args: { _comment_id: string; _pinned: boolean }
        Returns: boolean
      }
      set_video_comment_vote: {
        Args: { _comment_id: string; _vote: string }
        Returns: Json
      }
      set_video_metric_goal: {
        Args: {
          _duration_minutes: number
          _target_likes: number
          _target_shares: number
          _target_views: number
          _video_id: string
        }
        Returns: undefined
      }
      set_video_not_interested: {
        Args: { _value?: boolean; _video_id: string }
        Returns: boolean
      }
      social_features_allowed: { Args: { _user_id: string }; Returns: boolean }
      social_likes_get: {
        Args: { _ids: string[]; _kind: string }
        Returns: {
          id: string
          liked: boolean
          likes_count: number
        }[]
      }
      social_pair_is_locked: {
        Args: { a: string; b: string }
        Returns: boolean
      }
      social_text_receipt: { Args: { _request_id: string }; Returns: Json }
      social_users_get: {
        Args: {
          _followers: boolean
          _offset?: number
          _query?: string
          _user_id: string
        }
        Returns: {
          avatar_url: string
          bio: string
          display_name: string
          following: boolean
          id: string
          mutual: boolean
          verification_type: string
        }[]
      }
      start_conversation: { Args: { target_user_id: string }; Returns: string }
      submit_social_text: {
        Args: {
          _attachment_type?: string
          _attachment_url?: string
          _content: string
          _kind: string
          _parent_id?: string
          _request_id: string
          _target_id: string
        }
        Returns: Json
      }
      tick_video_auto_metrics: {
        Args: Record<PropertyKey, never>
        Returns: number
      }
      toggle_pin_conversation: {
        Args: { conv_id: string; pin: boolean }
        Returns: undefined
      }
      touch_last_seen: { Args: Record<PropertyKey, never>; Returns: undefined }
      touch_user_streak: {
        Args: Record<PropertyKey, never>
        Returns: {
          beneficio_streak: string
          streak_atual: number
          streak_maximo: number
        }[]
      }
      unblock_user: { Args: { target_user_id: string }; Returns: undefined }
      upsert_grouped_notification: {
        Args: {
          _body: string
          _group_key: string
          _link: string
          _title_template: string
          _type: Database["public"]["Enums"]["notification_type"]
          _user_id: string
        }
        Returns: undefined
      }
      upsert_social_notification: {
        Args: {
          _actor_id: string
          _body: string
          _group_key: string
          _link: string
          _plural_title: string
          _singular_title: string
          _type: Database["public"]["Enums"]["notification_type"]
          _user_id: string
        }
        Returns: undefined
      }
      video_copy_claim_jobs: {
        Args: { p_limit?: number }
        Returns: {
          attempts: number
          byte_length: number | null
          checked_at: string | null
          created_at: string
          id: string
          lease_until: string | null
          next_attempt_at: string
          object_key: string
          object_version: string
          sha256: string | null
          status: string
          video_id: string
        }[]
        SetofOptions: {
          from: "*"
          to: "video_copy_scan_jobs"
          isOneToOne: false
          isSetofReturn: true
        }
      }
      video_copy_enqueue: {
        Args: {
          p_object_key: string
          p_object_version: string
          p_video_id: string
        }
        Returns: string
      }
      video_copy_find_matches: {
        Args: { p_job_id: string }
        Returns: {
          matched_video_id: string
          same_creator: boolean
        }[]
      }
      video_copy_finish_job: {
        Args: {
          p_attempt: number
          p_byte_length?: number
          p_job_id: string
          p_sha256?: string
        }
        Returns: boolean
      }
      video_copy_validate_job: {
        Args: { p_attempt: number; p_job_id: string }
        Returns: boolean
      }
      video_viewer_warning_batch: { Args: { _videos: Json }; Returns: Json }
      video_viewer_warnings: {
        Args: { _source_url: string; _video_id: string }
        Returns: string[]
      }
      vip_ai_daily_limit: { Args: { _user_id: string }; Returns: number }
      vip_ai_plan_daily_limit: { Args: { _user_id: string }; Returns: number }
      vip_consume_my_ai_search: {
        Args: Record<PropertyKey, never>
        Returns: {
          allowed: boolean
          limit: number
          remaining: number
          used: number
        }[]
      }
      vip_delete_my_product: { Args: { _slot: number }; Returns: boolean }
      vip_extra_search_unit_price: {
        Args: Record<PropertyKey, never>
        Returns: number
      }
      vip_get_my_ai_usage: {
        Args: Record<PropertyKey, never>
        Returns: {
          limit: number
          remaining: number
          used: number
        }[]
      }
      vip_ml_proxy_request: { Args: { _path: string }; Returns: number }
      vip_ml_proxy_response: {
        Args: { _request_id: number }
        Returns: {
          content: string
          content_type: string
          error_msg: string
          ready: boolean
          status_code: number
          timed_out: boolean
        }[]
      }
      vip_publish_my_product: {
        Args: {
          _affiliate_url: string
          _category_id: string
          _pending_id: string
          _snapshot: Json
        }
        Returns: {
          home_product_id: string
          ml_product_id: string
          slot: number
        }[]
      }
    }
    Enums: {
      app_role: "admin" | "user" | "editor"
      notification_type:
        | "admin"
        | "promo"
        | "new_product"
        | "price_drop"
        | "price_up"
        | "product_back"
        | "price_reduction"
        | "abandoned_cart"
        | "favorite_discount"
        | "opportunity"
        | "streak"
        | "upgrade_suggestion"
        | "ranking"
        | "follow"
        | "video_like"
        | "video_comment"
        | "video_reply"
        | "live_started"
        | "new_message"
        | "video_share"
        | "video_save"
        | "video_safety_ai"
        | "video_safety_sensitive"
        | "video_safety_danger"
        | "video_safety_age"
        | "video_safety_review"
      seller_application_status:
        | "submitted"
        | "under_review"
        | "needs_correction"
        | "approved"
        | "rejected"
      seller_document_type: "cpf" | "cnpj"
    }
    CompositeTypes: {
      [_ in never]: never
    }
  }
}

type DatabaseWithoutInternals = Omit<Database, "__InternalSupabase">

type DefaultSchema = DatabaseWithoutInternals[Extract<keyof Database, "public">]

export type Tables<
  DefaultSchemaTableNameOrOptions extends
    | keyof (DefaultSchema["Tables"] & DefaultSchema["Views"])
    | { schema: keyof DatabaseWithoutInternals },
  TableName extends (DefaultSchemaTableNameOrOptions extends {
    schema: keyof DatabaseWithoutInternals
  }
    ? keyof (DatabaseWithoutInternals[DefaultSchemaTableNameOrOptions["schema"]]["Tables"] &
        DatabaseWithoutInternals[DefaultSchemaTableNameOrOptions["schema"]]["Views"])
    : never) = never,
> = DefaultSchemaTableNameOrOptions extends {
  schema: keyof DatabaseWithoutInternals
}
  ? (DatabaseWithoutInternals[DefaultSchemaTableNameOrOptions["schema"]]["Tables"] &
      DatabaseWithoutInternals[DefaultSchemaTableNameOrOptions["schema"]]["Views"])[TableName] extends {
      Row: infer R
    }
    ? R
    : never
  : DefaultSchemaTableNameOrOptions extends keyof (DefaultSchema["Tables"] &
        DefaultSchema["Views"])
    ? (DefaultSchema["Tables"] &
        DefaultSchema["Views"])[DefaultSchemaTableNameOrOptions] extends {
        Row: infer R
      }
      ? R
      : never
    : never

export type TablesInsert<
  DefaultSchemaTableNameOrOptions extends
    | keyof DefaultSchema["Tables"]
    | { schema: keyof DatabaseWithoutInternals },
  TableName extends (DefaultSchemaTableNameOrOptions extends {
    schema: keyof DatabaseWithoutInternals
  }
    ? keyof DatabaseWithoutInternals[DefaultSchemaTableNameOrOptions["schema"]]["Tables"]
    : never) = never,
> = DefaultSchemaTableNameOrOptions extends {
  schema: keyof DatabaseWithoutInternals
}
  ? DatabaseWithoutInternals[DefaultSchemaTableNameOrOptions["schema"]]["Tables"][TableName] extends {
      Insert: infer I
    }
    ? I
    : never
  : DefaultSchemaTableNameOrOptions extends keyof DefaultSchema["Tables"]
    ? DefaultSchema["Tables"][DefaultSchemaTableNameOrOptions] extends {
        Insert: infer I
      }
      ? I
      : never
    : never

export type TablesUpdate<
  DefaultSchemaTableNameOrOptions extends
    | keyof DefaultSchema["Tables"]
    | { schema: keyof DatabaseWithoutInternals },
  TableName extends (DefaultSchemaTableNameOrOptions extends {
    schema: keyof DatabaseWithoutInternals
  }
    ? keyof DatabaseWithoutInternals[DefaultSchemaTableNameOrOptions["schema"]]["Tables"]
    : never) = never,
> = DefaultSchemaTableNameOrOptions extends {
  schema: keyof DatabaseWithoutInternals
}
  ? DatabaseWithoutInternals[DefaultSchemaTableNameOrOptions["schema"]]["Tables"][TableName] extends {
      Update: infer U
    }
    ? U
    : never
  : DefaultSchemaTableNameOrOptions extends keyof DefaultSchema["Tables"]
    ? DefaultSchema["Tables"][DefaultSchemaTableNameOrOptions] extends {
        Update: infer U
      }
      ? U
      : never
    : never

export type Enums<
  DefaultSchemaEnumNameOrOptions extends
    | keyof DefaultSchema["Enums"]
    | { schema: keyof DatabaseWithoutInternals },
  EnumName extends (DefaultSchemaEnumNameOrOptions extends {
    schema: keyof DatabaseWithoutInternals
  }
    ? keyof DatabaseWithoutInternals[DefaultSchemaEnumNameOrOptions["schema"]]["Enums"]
    : never) = never,
> = DefaultSchemaEnumNameOrOptions extends {
  schema: keyof DatabaseWithoutInternals
}
  ? DatabaseWithoutInternals[DefaultSchemaEnumNameOrOptions["schema"]]["Enums"][EnumName]
  : DefaultSchemaEnumNameOrOptions extends keyof DefaultSchema["Enums"]
    ? DefaultSchema["Enums"][DefaultSchemaEnumNameOrOptions]
    : never

export type CompositeTypes<
  PublicCompositeTypeNameOrOptions extends
    | keyof DefaultSchema["CompositeTypes"]
    | { schema: keyof DatabaseWithoutInternals },
  CompositeTypeName extends (PublicCompositeTypeNameOrOptions extends {
    schema: keyof DatabaseWithoutInternals
  }
    ? keyof DatabaseWithoutInternals[PublicCompositeTypeNameOrOptions["schema"]]["CompositeTypes"]
    : never) = never,
> = PublicCompositeTypeNameOrOptions extends {
  schema: keyof DatabaseWithoutInternals
}
  ? DatabaseWithoutInternals[PublicCompositeTypeNameOrOptions["schema"]]["CompositeTypes"][CompositeTypeName]
  : PublicCompositeTypeNameOrOptions extends keyof DefaultSchema["CompositeTypes"]
    ? DefaultSchema["CompositeTypes"][PublicCompositeTypeNameOrOptions]
    : never

export const Constants = {
  public: {
    Enums: {
      app_role: ["admin", "user", "editor"],
      notification_type: [
        "admin",
        "promo",
        "new_product",
        "price_drop",
        "price_up",
        "product_back",
        "price_reduction",
        "abandoned_cart",
        "favorite_discount",
        "opportunity",
        "streak",
        "upgrade_suggestion",
        "ranking",
        "follow",
        "video_like",
        "video_comment",
        "video_reply",
        "live_started",
        "new_message",
        "video_share",
        "video_save",
        "video_safety_ai",
        "video_safety_sensitive",
        "video_safety_danger",
        "video_safety_age",
        "video_safety_review",
      ],
      seller_application_status: [
        "submitted",
        "under_review",
        "needs_correction",
        "approved",
        "rejected",
      ],
      seller_document_type: ["cpf", "cnpj"],
    },
  },
} as const
